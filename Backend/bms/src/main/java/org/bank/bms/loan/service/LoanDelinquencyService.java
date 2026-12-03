package org.bank.bms.loan.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.loan.dto.DefaultLoanRequestDto;
import org.bank.bms.loan.dto.LoanDelinquencySummaryDto;
import org.bank.bms.loan.dto.RecoveryActionRequestDto;
import org.bank.bms.loan.dto.RecoveryActionResponseDto;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanRecoveryAction;
import org.bank.bms.loan.entity.LoanRecoveryActionType;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanRepaymentSchedule;
import org.bank.bms.loan.entity.LoanLatePaymentCharge;
import org.bank.bms.loan.entity.LatePaymentChargeStatus;
import org.bank.bms.loan.entity.RepaymentScheduleStatus;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.loan.repository.LoanRecoveryActionRepository;
import org.bank.bms.loan.repository.LoanRepaymentScheduleRepository;
import org.bank.bms.loan.repository.LoanLatePaymentChargeRepository;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import jakarta.validation.Valid;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

@Service
@Slf4j
public class LoanDelinquencyService {

    private final LoanRepository loanRepository;
    private final LoanRepaymentScheduleRepository scheduleRepository;
    private final LoanLatePaymentChargeRepository latePaymentChargeRepository;
    private final BigDecimal lateFeePercentage;
    private final LoanRecoveryActionRepository recoveryActionRepository;
    private final UserRepository userRepository;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final ZoneId zoneId;
    private final int defaultReviewDays;

    public LoanDelinquencyService(
            LoanRepository loanRepository,
            LoanRepaymentScheduleRepository scheduleRepository,
            LoanLatePaymentChargeRepository latePaymentChargeRepository,
            LoanRecoveryActionRepository recoveryActionRepository,
            UserRepository userRepository,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher,
            @Value("${banking.loan.delinquency.zone:Asia/Kolkata}") String zone,
            @Value("${banking.loan.delinquency.default-review-days:90}") int defaultReviewDays,
            @Value("${banking.loan.late-fee.percentage:2.00}") BigDecimal lateFeePercentage
    ) {
        this.loanRepository = loanRepository;
        this.scheduleRepository = scheduleRepository;
        this.latePaymentChargeRepository = latePaymentChargeRepository;
        this.lateFeePercentage = lateFeePercentage;
        this.recoveryActionRepository = recoveryActionRepository;
        this.userRepository = userRepository;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
        this.zoneId = ZoneId.of(zone);
        if (defaultReviewDays < 1) {
            throw new IllegalArgumentException("Default review days must be positive");
        }
        if (lateFeePercentage == null
                || lateFeePercentage.compareTo(BigDecimal.ZERO) <= 0
                || lateFeePercentage.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(
                    "Late fee percentage must be greater than 0 and no more than 100"
            );
        }
        this.defaultReviewDays = defaultReviewDays;
    }

    /**
     * Runs daily. A schedule becomes overdue only after its due date has passed.
     * Notifications are published only for the PENDING -> OVERDUE transition,
     * so the daily job does not repeatedly notify for the same installment.
     */
    @Scheduled(
            cron = "${banking.loan.delinquency.cron:0 5 0 * * *}",
            zone = "${banking.loan.delinquency.zone:Asia/Kolkata}"
    )
    @Transactional
    public void detectOverdueInstallments() {
        LocalDate today = LocalDate.now(zoneId);
        List<LoanRepaymentSchedule> dueSchedules =
                scheduleRepository.findPendingSchedulesDueBeforeForUpdate(today);

        Map<UUID, List<LoanRepaymentSchedule>> newlyOverdueByLoan = new LinkedHashMap<>();
        List<LoanLatePaymentCharge> newlyAssessedCharges = new ArrayList<>();
        for (LoanRepaymentSchedule schedule : dueSchedules) {
            schedule.setStatus(RepaymentScheduleStatus.OVERDUE);

            // One percentage-based charge per overdue installment.
            if (latePaymentChargeRepository.findByRepaymentScheduleId(schedule.getId()).isEmpty()) {
                LoanLatePaymentCharge charge = new LoanLatePaymentCharge();
                charge.setLoan(schedule.getLoan());
                charge.setRepaymentSchedule(schedule);
                charge.setChargePercentage(lateFeePercentage);
                BigDecimal feeAmount = schedule.getScheduledEmi()
                        .multiply(lateFeePercentage)
                        .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                charge.setAmount(feeAmount.max(new BigDecimal("0.01")));
                charge.setStatus(LatePaymentChargeStatus.OUTSTANDING);
                newlyAssessedCharges.add(charge);
            }

            newlyOverdueByLoan
                    .computeIfAbsent(schedule.getLoan().getId(), ignored -> new ArrayList<>())
                    .add(schedule);
        }

        // Persist transitions and their charges before backfilling older overdue rows.
        scheduleRepository.saveAll(dueSchedules);
        if (!newlyAssessedCharges.isEmpty()) {
            latePaymentChargeRepository.saveAll(newlyAssessedCharges);
        }

        // Backfill charges for installments that were already overdue before
        // this feature was introduced.
        List<LoanLatePaymentCharge> backfilledCharges = new ArrayList<>();
        for (LoanRepaymentSchedule overdueSchedule :
                scheduleRepository.findOverdueSchedulesWithoutLateCharge()) {
            LoanLatePaymentCharge charge = assessLatePaymentCharge(overdueSchedule);
            if (charge != null) {
                backfilledCharges.add(charge);
            }
        }
        newlyAssessedCharges.addAll(backfilledCharges);

        newlyOverdueByLoan.forEach((loanId, schedules) -> {
            Loan loan = schedules.get(0).getLoan();
            String emiNumbers = schedules.stream()
                    .map(s -> String.valueOf(s.getEmiNumber()))
                    .reduce((a, b) -> a + ", " + b)
                    .orElse("");

            eventPublisher.publishEvent(new NotificationRequestedEvent(
                    loan.getCustomer().getUser().getId(),
                    "Loan EMI Overdue",
                    "EMI installment(s) " + emiNumbers
                            + " for loan " + loan.getId()
                            + " became overdue. A late charge of "
                            + newlyAssessedCharges.stream()
                            .filter(charge -> charge.getLoan().getId().equals(loanId))
                            .map(LoanLatePaymentCharge::getAmount)
                            .reduce(BigDecimal.ZERO, BigDecimal::add)
                            + " INR has been assessed where applicable. Please make the pending payment.",
                    NotificationType.LOAN
            ));
        });

        if (!dueSchedules.isEmpty()) {
            log.info("Marked {} loan EMI schedule(s) overdue across {} loan(s)",
                    dueSchedules.size(), newlyOverdueByLoan.size());
        }
    }

    @Transactional(readOnly = true)
    public Page<LoanDelinquencySummaryDto> getOverdueLoans(
            String search,
            int page,
            int size
    ) {
        if (page < 0) {
            throw new IllegalArgumentException("Page number cannot be negative");
        }
        if (size < 1 || size > 100) {
            throw new IllegalArgumentException("Page size must be between 1 and 100");
        }

        String normalizedSearch = search == null || search.isBlank()
                ? null : search.trim();
        Pageable pageable = PageRequest.of(
                page,
                size,
                Sort.by(Sort.Order.asc("appliedAt"), Sort.Order.asc("id"))
        );

        LocalDate today = LocalDate.now(zoneId);
        Page<Loan> loans = normalizedSearch == null
                ? loanRepository.findLoansWithOverdueSchedules(today, pageable)
                : loanRepository.searchLoansWithOverdueSchedules(
                normalizedSearch,
                today,
                pageable
        );

        return loans.map(loan -> toSummary(loan, today));
    }

    @Transactional
    public RecoveryActionResponseDto recordRecoveryAction(
            UUID loanId,
            @Valid RecoveryActionRequestDto request,
            String employeeSubject,
            String ipAddress
    ) {
        User employee = getActiveBankStaff(employeeSubject);
        Loan loan = loanRepository.findByIdForUpdate(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        ensureLoanIsInRecoveryScope(loan);
        ensureLoanHasPastDueInstallmentsForRecovery(loan, LocalDate.now(zoneId));

        if (request.actionType() == LoanRecoveryActionType.DEFAULT_CONFIRMED) {
            throw new IllegalArgumentException(
                    "Use the dedicated default confirmation endpoint for this action"
            );
        }
        if (request.actionType() == LoanRecoveryActionType.PROMISE_TO_PAY) {
            if (request.promisedPaymentDate() == null) {
                throw new IllegalArgumentException(
                        "Promised payment date is required for PROMISE_TO_PAY"
                );
            }
            if (request.promisedPaymentDate().isBefore(LocalDate.now(zoneId))) {
                throw new IllegalArgumentException(
                        "Promised payment date cannot be in the past"
                );
            }
        } else if (request.promisedPaymentDate() != null) {
            throw new IllegalArgumentException(
                    "Promised payment date is only valid for PROMISE_TO_PAY"
            );
        }

        LoanRecoveryAction action = new LoanRecoveryAction();
        action.setLoan(loan);
        action.setActor(employee);
        action.setActionType(request.actionType());
        action.setNotes(request.notes().trim());
        action.setPromisedPaymentDate(request.promisedPaymentDate());
        LoanRecoveryAction saved = recoveryActionRepository.save(action);

        auditLogService.logAction(
                employeeSubject,
                "LOAN_RECOVERY_ACTION_RECORDED",
                "LOAN",
                loan.getId(),
                "Recovery action " + request.actionType() + " recorded. Notes: " + request.notes(),
                ipAddress
        );

        return toRecoveryActionDto(saved);
    }

    @Transactional(readOnly = true)
    public List<RecoveryActionResponseDto> getRecoveryActions(UUID loanId) {
        if (!loanRepository.existsById(loanId)) {
            throw new ResourceNotFoundException("Loan not found");
        }
        return recoveryActionRepository.findByLoanIdOrderByCreatedAtDesc(loanId)
                .stream()
                .map(this::toRecoveryActionDto)
                .toList();
    }

    @Transactional
    public LoanDelinquencySummaryDto confirmDefault(
            UUID loanId,
            @Valid DefaultLoanRequestDto request,
            String employeeSubject,
            String ipAddress
    ) {
        User employee = getActiveBankStaff(employeeSubject);
        Loan loan = loanRepository.findByIdForUpdate(loanId)
                .orElseThrow(() -> new ResourceNotFoundException("Loan not found"));
        ensureLoanIsInRecoveryScope(loan);

        if (loan.getStatus() == LoanStatus.DEFAULTED) {
            throw new IllegalStateException("Loan is already marked as DEFAULTED");
        }

        LocalDate today = LocalDate.now(zoneId);

        // Lock all installments for this loan before evaluating or updating them.
        // This coordinates default confirmation with the delinquency scheduler
        // and foreclosure, which also operate on locked schedule rows.
        List<LoanRepaymentSchedule> lockedSchedules =
                scheduleRepository.findByLoanIdOrderByEmiNumberAscForUpdate(loanId);

        List<LoanRepaymentSchedule> unpaidDueSchedules = lockedSchedules.stream()
                .filter(schedule -> schedule.getDueDate().isBefore(today))
                .filter(schedule -> schedule.getStatus() == RepaymentScheduleStatus.PENDING
                        || schedule.getStatus() == RepaymentScheduleStatus.OVERDUE)
                .sorted(Comparator.comparing(LoanRepaymentSchedule::getDueDate))
                .toList();

        if (unpaidDueSchedules.isEmpty()) {
            throw new IllegalStateException(
                    "Loan has no unpaid installments past their due dates"
            );
        }

        LocalDate oldestDueDate = unpaidDueSchedules.get(0).getDueDate();
        long daysPastDue = ChronoUnit.DAYS.between(oldestDueDate, today);
        if (daysPastDue < defaultReviewDays) {
            throw new IllegalStateException(
                    "Loan is not eligible for default confirmation. It must reach at least "
                            + defaultReviewDays + " days past due. Current DPD: " + daysPastDue
            );
        }

        // Keep schedule state consistent even if the daily scheduler has not run yet.
        // Also assess a charge for an already-OVERDUE installment if its charge
        // record is missing (for example, after a previous partial rollout).
        for (LoanRepaymentSchedule schedule : unpaidDueSchedules) {
            if (schedule.getStatus() == RepaymentScheduleStatus.PENDING) {
                schedule.setStatus(RepaymentScheduleStatus.OVERDUE);
            }
            assessLatePaymentCharge(schedule);
        }
        scheduleRepository.saveAll(unpaidDueSchedules);

        loan.setStatus(LoanStatus.DEFAULTED);
        loanRepository.save(loan);

        LoanRecoveryAction action = new LoanRecoveryAction();
        action.setLoan(loan);
        action.setActor(employee);
        action.setActionType(LoanRecoveryActionType.DEFAULT_CONFIRMED);
        action.setNotes(request.reason().trim());
        recoveryActionRepository.save(action);

        auditLogService.logAction(
                employeeSubject,
                "LOAN_DEFAULT_CONFIRMED",
                "LOAN",
                loan.getId(),
                "Loan marked DEFAULTED at " + daysPastDue
                        + " DPD. Reason: " + request.reason(),
                ipAddress
        );

        eventPublisher.publishEvent(new NotificationRequestedEvent(
                loan.getCustomer().getUser().getId(),
                "Loan Status Updated",
                "Your loan has been referred to the bank's default and recovery process. "
                        + "Please contact the bank to discuss repayment.",
                NotificationType.LOAN
        ));

        return toSummary(loan, today);
    }

    private LoanLatePaymentCharge assessLatePaymentCharge(LoanRepaymentSchedule schedule) {
        if (latePaymentChargeRepository.findByRepaymentScheduleId(schedule.getId()).isPresent()) {
            return null;
        }

        BigDecimal feeAmount = schedule.getScheduledEmi()
                .multiply(lateFeePercentage)
                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);

        LoanLatePaymentCharge charge = new LoanLatePaymentCharge();
        charge.setLoan(schedule.getLoan());
        charge.setRepaymentSchedule(schedule);
        charge.setChargePercentage(lateFeePercentage);
        charge.setAmount(feeAmount.max(new BigDecimal("0.01")));
        charge.setStatus(LatePaymentChargeStatus.OUTSTANDING);
        return latePaymentChargeRepository.save(charge);
    }

    private User getActiveBankStaff(String keycloakSubject) {
        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException("Employee user not found"));
        if (!"ACTIVE".equals(user.getStatus()) || !"BANK_STAFF".equals(user.getRole())) {
            throw new AccessDeniedException("Only active bank staff can manage loan recovery");
        }
        return user;
    }

    private void ensureLoanIsInRecoveryScope(Loan loan) {
        if (loan.getStatus() != LoanStatus.DISBURSED
                && loan.getStatus() != LoanStatus.ACTIVE
                && loan.getStatus() != LoanStatus.DEFAULTED) {
            throw new IllegalStateException(
                    "Recovery actions are only available for disbursed, active or defaulted loans"
            );
        }
    }

    private void ensureLoanHasPastDueInstallmentsForRecovery(Loan loan, LocalDate today) {
        // A defaulted loan remains under recovery even if the customer has since
        // caught up on overdue installments. Staff may still need to record notes
        // or contact attempts while the defaulted loan is being resolved.
        if (loan.getStatus() == LoanStatus.DEFAULTED) {
            return;
        }

        boolean hasPastDueUnpaidInstallment =
                !scheduleRepository.findUnpaidSchedulesDueBefore(loan.getId(), today).isEmpty();
        if (!hasPastDueUnpaidInstallment) {
            throw new IllegalStateException(
                    "Recovery actions can only be recorded for loans with unpaid installments past their due dates"
            );
        }
    }

    private LoanDelinquencySummaryDto toSummary(Loan loan, LocalDate today) {
        // Include both OVERDUE schedules and PENDING schedules whose due dates
        // have passed. This keeps the dashboard accurate if the scheduler has
        // not yet processed a past-due installment.
        List<LoanRepaymentSchedule> overdue =
                scheduleRepository.findUnpaidSchedulesDueBefore(loan.getId(), today);

        if (overdue.isEmpty()) {
            throw new IllegalStateException(
                    "Past-due schedule data changed while building the dashboard"
            );
        }

        LocalDate oldestDueDate = overdue.get(0).getDueDate();
        long daysPastDue = Math.max(0, ChronoUnit.DAYS.between(oldestDueDate, today));
        BigDecimal overdueAmount = overdue.stream()
                .map(LoanRepaymentSchedule::getScheduledEmi)
                .reduce(BigDecimal.ZERO, BigDecimal::add);

        String customerName = loan.getCustomer().getFirstName()
                + " " + loan.getCustomer().getLastName();
        String stage;
        if (daysPastDue >= defaultReviewDays) {
            stage = "DEFAULT_REVIEW_ELIGIBLE";
        } else if (daysPastDue >= 60) {
            stage = "SEVERE_DELINQUENCY";
        } else if (daysPastDue >= 30) {
            stage = "DELINQUENT";
        } else {
            stage = "EARLY_DELINQUENCY";
        }

        return new LoanDelinquencySummaryDto(
                loan.getId(),
                loan.getCustomer().getId(),
                customerName,
                loan.getCustomer().getUser().getEmail(),
                loan.getLoanType(),
                loan.getApprovedAmount(),
                loan.getOutstandingAmount(),
                overdue.size(),
                overdueAmount,
                oldestDueDate,
                daysPastDue,
                stage,
                loan.getStatus()
        );
    }

    private RecoveryActionResponseDto toRecoveryActionDto(LoanRecoveryAction action) {
        return new RecoveryActionResponseDto(
                action.getId(),
                action.getLoan().getId(),
                action.getActor().getId(),
                action.getActor().getEmail(),
                action.getActionType(),
                action.getNotes(),
                action.getPromisedPaymentDate(),
                action.getCreatedAt()
        );
    }
}
