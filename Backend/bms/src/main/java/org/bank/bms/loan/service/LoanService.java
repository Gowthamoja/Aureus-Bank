
package org.bank.bms.loan.service;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.loan.dto.*;
import org.bank.bms.transaction.service.TransactionService;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.loan.repository.LoanRepaymentRepository;
import org.bank.bms.loan.repository.LoanLatePaymentChargeRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import jakarta.persistence.criteria.Join;
import jakarta.persistence.criteria.Predicate;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.Locale;
import java.util.UUID;

@Service
public class LoanService {

    private final LoanRepository loanRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final AccountRepository accountRepository;
    private final LoanCalculationService loanCalculationService;
    private final TransactionService transactionService;
    private final LoanRepaymentRepository loanRepaymentRepository;
    private final LoanLatePaymentChargeRepository loanLatePaymentChargeRepository;
    private final LoanRepaymentScheduleService loanRepaymentScheduleService;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    @Value("${banking.loan.delinquency.zone:Asia/Kolkata}")
    private String bankingTimeZone = "Asia/Kolkata";

    public LoanService(
            LoanRepository loanRepository,
            UserRepository userRepository,
            CustomerRepository customerRepository,
            AccountRepository accountRepository,
            LoanCalculationService loanCalculationService,
            TransactionService transactionService,
            LoanRepaymentRepository loanRepaymentRepository,
            LoanLatePaymentChargeRepository loanLatePaymentChargeRepository,
            LoanRepaymentScheduleService loanRepaymentScheduleService,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.loanRepository = loanRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.accountRepository = accountRepository;
        this.loanCalculationService = loanCalculationService;
        this.transactionService = transactionService;
        this.loanRepaymentRepository = loanRepaymentRepository;
        this.loanLatePaymentChargeRepository = loanLatePaymentChargeRepository;
        this.loanRepaymentScheduleService = loanRepaymentScheduleService;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public LoanResponseDto applyForLoan(
            String keycloakSubject,
            ApplyLoanRequestDto request,
            String ipAddress
    ) {

        // Find the authenticated user
        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() ->
                        new RuntimeException("User not found"));

        if (!"ACTIVE".equals(user.getStatus())
                || !"CUSTOMER".equals(user.getRole())) {
            throw new org.bank.bms.exception.AccessDeniedException(
                    "Only active customers can apply for loans"
            );
        }

        // Find the customer associated with that user
        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() ->
                        new RuntimeException("Customer profile not found"));

        // Find the requested disbursement account
        Account account = accountRepository.findById(request.accountId())
                .orElseThrow(() ->
                        new RuntimeException("Account not found"));

        // Ensure the account belongs to the authenticated customer
        if (!account.getCustomer().getId().equals(customer.getId())) {
            throw new RuntimeException(
                    "You cannot apply for a loan using another customer's account");
        }

        // Loan applications require an active account
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Loan applications can only be submitted using an active account");
        }

        // Create the loan application
        Loan loan = new Loan();

        loan.setCustomer(customer);
        loan.setDisbursementAccount(account);
        loan.setLoanType(request.loanType());
        loan.setRequestedAmount(request.requestedAmount());
        loan.setTenureMonths(request.tenureMonths());
        loan.setPurpose(request.purpose());
        loan.setStatus(LoanStatus.APPLIED);

        // Approval-related fields remain unset until review
        loan.setApprovedAmount(null);
        loan.setAnnualInterestRate(null);
        loan.setEmiAmount(null);
        loan.setOutstandingAmount(BigDecimal.ZERO);

        Loan savedLoan = loanRepository.saveAndFlush(loan);

        auditLogService.logAction(
                keycloakSubject,
                "LOAN_APPLIED",
                "LOAN",
                savedLoan.getId(),
                "Customer applied for a "
                        + savedLoan.getLoanType()
                        + " loan of INR "
                        + savedLoan.getRequestedAmount()
                        + " using account "
                        + savedLoan.getDisbursementAccount().getAccountNumber(),
                ipAddress
        );

        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        savedLoan.getCustomer().getUser().getId(),
                        "Loan Application Submitted",
                        "Your loan application for INR "
                                + savedLoan.getRequestedAmount()
                                + " has been submitted successfully.",
                        NotificationType.LOAN
                )
        );

        return toLoanResponseDto(savedLoan);
    }

    /**
     * Returns the staff work queue. By default, only applications that need a
     * decision or are approved and awaiting disbursement are included.
     */
    @Transactional(readOnly = true)
    public Page<LoanStaffApplicationSummaryDto> getStaffLoanApplications(
            LoanStatus status,
            String search,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("Page index cannot be negative");
        }
        if (size < 1 || size > 50) {
            throw new IllegalArgumentException("Page size must be between 1 and 50");
        }

        String normalizedSearch = search == null
                ? ""
                : search.trim().toLowerCase(Locale.ROOT);
        if (normalizedSearch.length() > 100) {
            throw new IllegalArgumentException("Search text cannot exceed 100 characters");
        }

        Specification<Loan> specification = (root, query, criteriaBuilder) -> {
            Join<Loan, Customer> customer = root.join("customer");
            Join<Customer, User> user = customer.join("user");
            Join<Loan, Account> account = root.join("disbursementAccount");

            Predicate statusPredicate;
            if (status != null) {
                statusPredicate = criteriaBuilder.equal(root.get("status"), status);
            } else {
                statusPredicate = root.get("status").in(
                        LoanStatus.APPLIED,
                        LoanStatus.UNDER_REVIEW,
                        LoanStatus.APPROVED
                );
            }

            if (normalizedSearch.isEmpty()) {
                return statusPredicate;
            }

            String pattern = "%" + normalizedSearch + "%";
            Predicate searchPredicate = criteriaBuilder.or(
                    criteriaBuilder.like(criteriaBuilder.lower(customer.get("firstName")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(customer.get("lastName")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(user.get("email")), pattern),
                    criteriaBuilder.like(criteriaBuilder.lower(account.get("accountNumber")), pattern)
            );
            return criteriaBuilder.and(statusPredicate, searchPredicate);
        };

        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Direction.DESC, "appliedAt")
        );

        return loanRepository.findAll(specification, pageable)
                .map(loan -> new LoanStaffApplicationSummaryDto(
                        loan.getId(),
                        loan.getCustomer().getFirstName() + " " + loan.getCustomer().getLastName(),
                        loan.getLoanType(),
                        loan.getRequestedAmount(),
                        loan.getTenureMonths(),
                        loan.getStatus(),
                        loan.getAppliedAt()
                ));
    }

    /**
     * Loads a single application dossier. Customer contact details are only
     * returned when an authorized staff member opens the application, and that
     * access is recorded in the audit trail.
     */
    @Transactional
    public LoanStaffApplicationDetailsDto getStaffLoanApplication(
            UUID loanId,
            String staffKeycloakSubject,
            String ipAddress
    ) {
        Loan loan = loanRepository.findStaffApplicationById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan application not found"));

        Customer customer = loan.getCustomer();
        Account account = loan.getDisbursementAccount();
        String accountNumber = account.getAccountNumber();
        String maskedAccountNumber = accountNumber == null || accountNumber.length() < 4
                ? "••••"
                : "••••••••" + accountNumber.substring(accountNumber.length() - 4);

        auditLogService.logAction(
                staffKeycloakSubject,
                "LOAN_APPLICATION_VIEWED",
                "LOAN",
                loan.getId(),
                "Staff opened loan application details for customer "
                        + customer.getId(),
                ipAddress
        );

        return new LoanStaffApplicationDetailsDto(
                loan.getId(),
                customer.getId(),
                customer.getFirstName() + " " + customer.getLastName(),
                customer.getUser().getEmail(),
                customer.getPhone(),
                account.getId(),
                maskedAccountNumber,
                account.getAccountType(),
                account.getStatus(),
                loan.getLoanType(),
                loan.getRequestedAmount(),
                loan.getApprovedAmount(),
                loan.getAnnualInterestRate(),
                loan.getTenureMonths(),
                loan.getEmiAmount(),
                loan.getOutstandingAmount(),
                loan.getStatus(),
                loan.getPurpose(),
                loan.getRejectionReason(),
                loan.getAppliedAt(),
                loan.getReviewedAt(),
                loan.getDisbursedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<LoanResponseDto> getMyLoans(String keycloakSubject) {

        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() ->
                        new RuntimeException("User not found"));

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() ->
                        new RuntimeException("Customer profile not found"));

        return loanRepository.findByCustomerIdOrderByAppliedAtDesc(
                        customer.getId()
                )
                .stream()
                .map(this::toLoanResponseDto)
                .toList();
    }

    @Transactional
    public LoanResponseDto startLoanReview(
            UUID loanId,
            String staffKeycloakSubject,
            String ipAddress
    ) {
        Loan loan = loanRepository.findByIdForUpdate(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan application not found"));

        if (loan.getStatus() != LoanStatus.APPLIED) {
            throw new IllegalStateException(
                    "Only newly submitted loan applications can be moved into review"
            );
        }

        loan.setStatus(LoanStatus.UNDER_REVIEW);
        Loan savedLoan = loanRepository.save(loan);

        auditLogService.logAction(
                staffKeycloakSubject,
                "LOAN_REVIEW_STARTED",
                "LOAN",
                savedLoan.getId(),
                "Staff started reviewing the loan application",
                ipAddress
        );

        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        savedLoan.getCustomer().getUser().getId(),
                        "Loan Application Under Review",
                        "Your loan application is now being reviewed by the bank.",
                        NotificationType.LOAN
                )
        );

        return toLoanResponseDto(savedLoan);
    }

    @Transactional
    public LoanResponseDto reviewLoan(
            UUID loanId,
            LoanReviewRequestDto request,
            String staffKeycloakSubject,
            String ipAddress
    ) {

        Loan loan = loanRepository.findByIdForUpdate(loanId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Loan application not found"));

        // Only applications awaiting review can be reviewed
        if (loan.getStatus() != LoanStatus.APPLIED
                && loan.getStatus() != LoanStatus.UNDER_REVIEW) {
            throw new IllegalStateException(
                    "This loan application cannot be reviewed");
        }

        // If the loan is rejected
        if (Boolean.FALSE.equals(request.approved())) {

            if (request.rejectionReason() == null
                    || request.rejectionReason().isBlank()) {
                throw new IllegalArgumentException(
                        "Rejection reason is required");
            }

            loan.setStatus(LoanStatus.REJECTED);
            loan.setRejectionReason(request.rejectionReason());
            loan.setReviewedAt(OffsetDateTime.now(ZoneId.of(bankingTimeZone)));

            Loan savedLoan = loanRepository.save(loan);

            auditLogService.logAction(
                    staffKeycloakSubject,
                    "LOAN_REJECTED",
                    "LOAN",
                    savedLoan.getId(),
                    "Loan application rejected. Reason: "
                            + savedLoan.getRejectionReason(),
                    ipAddress
            );

            eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            savedLoan.getCustomer().getUser().getId(),
                            "Loan Application Rejected",
                            "Your loan application has been rejected. Reason: "
                                    + savedLoan.getRejectionReason(),
                            NotificationType.LOAN
                    )
            );

            return toLoanResponseDto(savedLoan);
        }

        // If the loan is approved
        if (Boolean.TRUE.equals(request.approved())) {

            if (request.approvedAmount() == null
                    || request.approvedAmount().compareTo(BigDecimal.ZERO) <= 0
                    || request.annualInterestRate() == null
                    || request.annualInterestRate().compareTo(BigDecimal.ZERO) < 0) {
                throw new IllegalArgumentException(
                        "A positive approved amount and a non-negative annual interest rate are required");
            }

            if (request.approvedAmount()
                    .compareTo(loan.getRequestedAmount()) > 0) {
                throw new IllegalArgumentException(
                        "Approved amount cannot exceed requested amount");
            }

            loan.setApprovedAmount(request.approvedAmount());
            loan.setAnnualInterestRate(request.annualInterestRate());

            // Calculate EMI
            BigDecimal emi = loanCalculationService.calculateEmi(
                    request.approvedAmount(),
                    request.annualInterestRate(),
                    loan.getTenureMonths()
            );

            loan.setEmiAmount(emi);
            loan.setOutstandingAmount(request.approvedAmount());
            loan.setStatus(LoanStatus.APPROVED);
            loan.setReviewedAt(OffsetDateTime.now(ZoneId.of(bankingTimeZone)));

            Loan savedLoan = loanRepository.save(loan);

            auditLogService.logAction(
                    staffKeycloakSubject,
                    "LOAN_APPROVED",
                    "LOAN",
                    savedLoan.getId(),
                    "Loan application approved for INR "
                            + savedLoan.getApprovedAmount()
                            + " at "
                            + savedLoan.getAnnualInterestRate()
                            + "% annual interest rate",
                    ipAddress
            );

            eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            savedLoan.getCustomer().getUser().getId(),
                            "Loan Application Approved",
                            "Congratulations! Your loan application has been approved for INR "
                                    + savedLoan.getApprovedAmount()
                                    + ". Your loan is awaiting disbursement.",
                            NotificationType.LOAN
                    )
            );

            return toLoanResponseDto(savedLoan);
        }

        throw new IllegalArgumentException("Invalid loan review decision");
    }

    @Transactional
    public LoanResponseDto disburseLoan(
            UUID loanId,
            String staffKeycloakSubject,
            String ipAddress
    ) {

        // Find and lock the loan
        Loan loan = loanRepository.findByIdForUpdate(loanId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Loan application not found"));

        // Only approved loans can be disbursed
        if (loan.getStatus() != LoanStatus.APPROVED) {
            throw new IllegalStateException(
                    "Only approved loans can be disbursed");
        }

        // Perform the actual money movement
        transactionService.disburseLoan(
                loan,
                staffKeycloakSubject
        );

        // Update the loan status and disbursement timestamp
        loan.setStatus(LoanStatus.DISBURSED);
        loan.setDisbursedAt(OffsetDateTime.now(ZoneId.of(bankingTimeZone)));

        // Generate the monthly EMI repayment schedule
        loanRepaymentScheduleService.generateSchedule(loan);

        Loan savedLoan = loanRepository.save(loan);

        // Record loan disbursement in audit logs
        auditLogService.logAction(
                staffKeycloakSubject,
                "LOAN_DISBURSED",
                "LOAN",
                savedLoan.getId(),
                "Loan of INR " + savedLoan.getApprovedAmount()
                        + " disbursed to account "
                        + savedLoan.getDisbursementAccount().getAccountNumber(),
                ipAddress
        );

        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        savedLoan.getCustomer().getUser().getId(),
                        "Loan Amount Disbursed",
                        "Your approved loan amount of INR "
                                + savedLoan.getApprovedAmount()
                                + " has been successfully disbursed to your account.",
                        NotificationType.LOAN
                )
        );

        return toLoanResponseDto(savedLoan);
    }

    @Transactional(readOnly = true)
    public List<LoanRepaymentResponseDto> getLoanRepayments(
            String keycloakSubject,
            UUID loanId
    ) {

        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User not found"
                ));

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer not found"
                ));

        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Loan not found"
                ));

        if (!loan.getCustomer().getId().equals(customer.getId())) {
            throw new ResourceNotFoundException("Loan not found");
        }

        return loanRepaymentRepository
                .findByLoanIdOrderByRepaymentDateDesc(loanId)
                .stream()
                .map(repayment -> new LoanRepaymentResponseDto(
                        repayment.getId(),
                        repayment.getLoan().getId(),
                        repayment.getTransaction().getId(),
                        repayment.getAmount(),
                        repayment.getPrincipalPaid(),
                        repayment.getInterestPaid(),
                        repayment.getLateFeePaid(),
                        repayment.getOutstandingBalance(),
                        repayment.getRepaymentDate()
                ))
                .toList();
    }

    @Transactional(readOnly = true)
    public List<LatePaymentChargeResponseDto> getLatePaymentCharges(
            String keycloakSubject,
            UUID loanId
    ) {
        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));

        if (!loan.getCustomer().getId().equals(customer.getId())) {
            throw new ResourceNotFoundException("Loan not found");
        }

        return loanLatePaymentChargeRepository.findByLoanIdOrderByAssessedAtDesc(loanId)
                .stream()
                .map(charge -> new LatePaymentChargeResponseDto(
                        charge.getId(),
                        charge.getLoan().getId(),
                        charge.getRepaymentSchedule().getId(),
                        charge.getRepaymentSchedule().getEmiNumber(),
                        charge.getChargePercentage(),
                        charge.getAmount(),
                        charge.getStatus(),
                        charge.getAssessedAt(),
                        charge.getPaidAt()
                ))
                .toList();
    }

    // Converts the Loan entity into a LoanResponseDto
    private LoanResponseDto toLoanResponseDto(Loan loan) {

        return new LoanResponseDto(
                loan.getId(),
                loan.getCustomer().getId(),
                loan.getDisbursementAccount().getId(),
                loan.getLoanType(),
                loan.getRequestedAmount(),
                loan.getApprovedAmount(),
                loan.getAnnualInterestRate(),
                loan.getTenureMonths(),
                loan.getEmiAmount(),
                loan.getOutstandingAmount(),
                loan.getStatus(),
                loan.getPurpose(),
                loan.getRejectionReason(),
                loan.getAppliedAt(),
                loan.getReviewedAt(),
                loan.getDisbursedAt(),
                loan.getCreatedAt(),
                loan.getUpdatedAt()
        );
    }

    @Transactional(readOnly = true)
    public List<LoanRepaymentScheduleResponseDto> getLoanRepaymentSchedule(
            String keycloakSubject,
            UUID loanId
    ) {
        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Customer not found"));

        Loan loan = loanRepository.findById(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));

        if (!loan.getCustomer().getId().equals(customer.getId())) {
            throw new ResourceNotFoundException("Loan not found");
        }

        return loanRepaymentScheduleService.getSchedule(loanId);
    }

}
