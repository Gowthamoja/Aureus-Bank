package org.bank.bms.compliance.service;

import org.bank.bms.compliance.entity.AmlAlertType;
import org.bank.bms.compliance.entity.AmlCaseActivity;
import org.bank.bms.compliance.entity.AmlCaseActivityType;
import org.bank.bms.compliance.entity.AmlCaseStatus;
import org.bank.bms.compliance.entity.AmlInvestigationCase;
import org.bank.bms.compliance.entity.ComplianceAlert;
import org.bank.bms.compliance.repository.AmlCaseActivityRepository;
import org.bank.bms.compliance.repository.AmlInvestigationCaseRepository;
import org.bank.bms.compliance.repository.ComplianceAlertRepository;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.repository.CustomerRepository;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;

@Service
public class AmlMonitoringService {

    private static final BigDecimal HIGH_CUMULATIVE_THRESHOLD =
            new BigDecimal("1000000");

    private static final long HIGH_FREQUENCY_THRESHOLD = 10;

    private static final BigDecimal RAPID_IN_OUT_THRESHOLD =
            new BigDecimal("300000");

    private static final List<AmlCaseStatus> ACTIVE_CASE_STATUSES =
            List.of(
                    AmlCaseStatus.OPEN,
                    AmlCaseStatus.UNDER_INVESTIGATION,
                    AmlCaseStatus.ESCALATED,
                    AmlCaseStatus.REPORTING
            );

    private final TransactionRepository transactionRepository;
    private final ComplianceAlertRepository complianceAlertRepository;
    private final AmlInvestigationCaseRepository caseRepository;
    private final AmlCaseActivityRepository activityRepository;
    private final CustomerRepository customerRepository;

    public AmlMonitoringService(
            TransactionRepository transactionRepository,
            ComplianceAlertRepository complianceAlertRepository,
            AmlInvestigationCaseRepository caseRepository,
            AmlCaseActivityRepository activityRepository,
            CustomerRepository customerRepository
    ) {
        this.transactionRepository = transactionRepository;
        this.complianceAlertRepository = complianceAlertRepository;
        this.caseRepository = caseRepository;
        this.activityRepository = activityRepository;
        this.customerRepository = customerRepository;
    }

    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void evaluateCompletedTransaction(UUID transactionId) {

        Transaction transaction = transactionRepository.findById(transactionId)
                .orElse(null);

        if (transaction == null
                || transaction.getStatus() != TransactionStatus.COMPLETED) {
            return;
        }

        TransactionType type = transaction.getTransactionType();

        if (type != TransactionType.DEPOSIT
                && type != TransactionType.WITHDRAWAL
                && type != TransactionType.TRANSFER) {
            return;
        }

        Map<UUID, Customer> customers = new LinkedHashMap<>();

        if (transaction.getFromAccount() != null
                && transaction.getFromAccount().getCustomer() != null) {

            Customer customer =
                    transaction.getFromAccount().getCustomer();

            customers.put(customer.getId(), customer);
        }

        if (transaction.getToAccount() != null
                && transaction.getToAccount().getCustomer() != null) {

            Customer customer =
                    transaction.getToAccount().getCustomer();

            customers.put(customer.getId(), customer);
        }

        // Lock customer rows in deterministic UUID order. This serializes case
        // creation for a customer across concurrent outbox workers and prevents
        // duplicate active cases racing against the partial unique index.
        customers.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .forEach(entry -> {
                    Customer lockedCustomer = customerRepository
                            .findByIdForUpdate(entry.getKey())
                            .orElse(entry.getValue());

                    evaluateCustomer(lockedCustomer, transaction);
                });
    }

    private void evaluateCustomer(
            Customer customer,
            Transaction triggeringTransaction
    ) {
        OffsetDateTime until = triggeringTransaction.getCompletedAt() != null
                ? triggeringTransaction.getCompletedAt()
                : triggeringTransaction.getCreatedAt();

        OffsetDateTime since = until.minusHours(24);

        BigDecimal totalActivity = Objects.requireNonNullElse(
                transactionRepository.sumCompletedActivityByCustomerSince(
                        customer.getId(), since, until
                ),
                BigDecimal.ZERO
        );

        long transactionCount =
                transactionRepository.countCompletedActivityByCustomerSince(
                        customer.getId(), since, until
                );

        BigDecimal incomingAmount = Objects.requireNonNullElse(
                transactionRepository.sumCompletedIncomingByCustomerSince(
                        customer.getId(), since, until
                ),
                BigDecimal.ZERO
        );

        BigDecimal outgoingAmount = Objects.requireNonNullElse(
                transactionRepository.sumCompletedOutgoingByCustomerSince(
                        customer.getId(), since, until
                ),
                BigDecimal.ZERO
        );

        if (totalActivity.compareTo(HIGH_CUMULATIVE_THRESHOLD) >= 0) {
            createAlertIfNotExists(
                    customer,
                    triggeringTransaction,
                    AmlAlertType.HIGH_CUMULATIVE_ACTIVITY,
                    "Customer completed transaction activity during the last "
                            + "24 hours has reached ₹"
                            + totalActivity.toPlainString()
            );
        }

        if (transactionCount >= HIGH_FREQUENCY_THRESHOLD) {
            createAlertIfNotExists(
                    customer,
                    triggeringTransaction,
                    AmlAlertType.HIGH_TRANSACTION_FREQUENCY,
                    "Customer completed " + transactionCount
                            + " transactions during the last 24 hours"
            );
        }

        if (incomingAmount.compareTo(RAPID_IN_OUT_THRESHOLD) >= 0
                && outgoingAmount.compareTo(RAPID_IN_OUT_THRESHOLD) >= 0) {
            createAlertIfNotExists(
                    customer,
                    triggeringTransaction,
                    AmlAlertType.RAPID_IN_OUT_MOVEMENT,
                    "Customer has received ₹"
                            + incomingAmount.toPlainString()
                            + " and sent ₹"
                            + outgoingAmount.toPlainString()
                            + " during the last 24 hours"
            );
        }
    }

    private void createAlertIfNotExists(
            Customer customer,
            Transaction triggeringTransaction,
            AmlAlertType alertType,
            String description
    ) {
        boolean alreadyExists =
                complianceAlertRepository
                        .existsByCustomer_IdAndTriggeringTransaction_IdAndAlertType(
                                customer.getId(),
                                triggeringTransaction.getId(),
                                alertType
                        );

        if (alreadyExists) {
            return;
        }

        AmlInvestigationCase investigationCase =
                findOrCreateActiveCase(customer);

        ComplianceAlert alert = new ComplianceAlert();
        alert.setCustomer(customer);
        alert.setTriggeringTransaction(triggeringTransaction);
        alert.setInvestigationCase(investigationCase);
        alert.setAlertType(alertType);
        alert.setDescription(description);

        ComplianceAlert savedAlert =
                complianceAlertRepository.save(alert);

        recordActivity(
                investigationCase,
                AmlCaseActivityType.ALERT_LINKED,
                "New AML alert linked: " + savedAlert.getId()
                        + " (" + alertType + ")",
                savedAlert.getId()
        );
    }

    private AmlInvestigationCase findOrCreateActiveCase(Customer customer) {

        return caseRepository
                .findFirstByCustomer_IdAndStatusInOrderByCreatedAtDesc(
                        customer.getId(),
                        ACTIVE_CASE_STATUSES
                )
                .orElseGet(() -> createCase(customer));
    }

    private AmlInvestigationCase createCase(Customer customer) {

        AmlInvestigationCase investigationCase =
                new AmlInvestigationCase();

        investigationCase.setCustomer(customer);
        investigationCase.setStatus(AmlCaseStatus.OPEN);
        investigationCase.setCaseReference(generateCaseReference());

        AmlInvestigationCase savedCase =
                caseRepository.saveAndFlush(investigationCase);

        recordActivity(
                savedCase,
                AmlCaseActivityType.CASE_OPENED,
                "AML investigation case automatically opened after detection of suspicious transaction activity",
                null
        );

        return savedCase;
    }

    private void recordActivity(
            AmlInvestigationCase investigationCase,
            AmlCaseActivityType activityType,
            String message,
            UUID relatedAlertId
    ) {
        AmlCaseActivity activity = new AmlCaseActivity();
        activity.setInvestigationCase(investigationCase);
        activity.setActivityType(activityType);
        activity.setMessage(message);
        activity.setRelatedAlertId(relatedAlertId);

        // Null actor represents an automated system action.
        activityRepository.save(activity);
    }

    private String generateCaseReference() {

        String date = OffsetDateTime.now().format(
                DateTimeFormatter.ofPattern("yyyyMMdd")
        );

        String uniquePart = UUID.randomUUID()
                .toString()
                .substring(0, 8)
                .toUpperCase();

        return "AML-" + date + "-" + uniquePart;
    }
}
