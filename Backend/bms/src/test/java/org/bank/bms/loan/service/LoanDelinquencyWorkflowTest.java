package org.bank.bms.loan.service;

import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.loan.entity.*;
import org.bank.bms.loan.repository.*;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanDelinquencyWorkflowTest {
    @Mock LoanRepository loanRepository;
    @Mock LoanRepaymentScheduleRepository scheduleRepository;
    @Mock LoanLatePaymentChargeRepository chargeRepository;
    @Mock LoanRecoveryActionRepository recoveryRepository;
    @Mock UserRepository userRepository;
    @Mock AuditLogService auditLogService;
    @Mock ApplicationEventPublisher eventPublisher;

    LoanDelinquencyService service;
    User customerUser;
    Customer customer;
    Loan loan;
    LoanRepaymentSchedule schedule;
    UUID loanId;

    @BeforeEach
    void setUp() {
        service = new LoanDelinquencyService(loanRepository, scheduleRepository,
                chargeRepository, recoveryRepository, userRepository,
                auditLogService, eventPublisher, "Asia/Kolkata", 90,
                new BigDecimal("2.00"));
        customerUser = new User("customer-1", "customer@example.com");
        customerUser.setId(UUID.randomUUID());
        customer = new Customer(customerUser, "Asha", "Rao", null,
                "9876543210", "Road", "Hyderabad", "500001");
        customer.setId(UUID.randomUUID());
        loanId = UUID.randomUUID();
        loan = new Loan();
        loan.setId(loanId);
        loan.setCustomer(customer);
        loan.setLoanType(LoanType.PERSONAL);
        loan.setApprovedAmount(new BigDecimal("100000.00"));
        loan.setOutstandingAmount(new BigDecimal("80000.00"));
        loan.setStatus(LoanStatus.ACTIVE);
        loan.setAppliedAt(OffsetDateTime.now());
        schedule = new LoanRepaymentSchedule();
        schedule.setId(UUID.randomUUID());
        schedule.setLoan(loan);
        schedule.setEmiNumber(1);
        schedule.setDueDate(LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).minusDays(10));
        schedule.setScheduledEmi(new BigDecimal("5000.00"));
        schedule.setPrincipalDue(new BigDecimal("4500.00"));
        schedule.setInterestDue(new BigDecimal("500.00"));
        schedule.setStatus(RepaymentScheduleStatus.PENDING);
    }


    @Test
    void recordRecoveryAction_shouldSaveActionForActiveBankStaff() {
        User staff = new User("staff-1", "staff@example.com");
        staff.setId(UUID.randomUUID());
        staff.setRole("BANK_STAFF");
        staff.setStatus("ACTIVE");
        when(userRepository.findByKeycloakSubject("staff-1")).thenReturn(Optional.of(staff));
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        when(scheduleRepository.findUnpaidSchedulesDueBefore(eq(loanId), any(LocalDate.class)))
                .thenReturn(List.of(schedule));
        when(recoveryRepository.save(any(LoanRecoveryAction.class))).thenAnswer(invocation -> {
            LoanRecoveryAction action = invocation.getArgument(0);
            action.setId(UUID.randomUUID());
            action.setCreatedAt(OffsetDateTime.now());
            return action;
        });

        var response = service.recordRecoveryAction(loanId,
                new org.bank.bms.loan.dto.RecoveryActionRequestDto(
                        LoanRecoveryActionType.CONTACT_ATTEMPT, "  Spoke to customer  ", null),
                "staff-1", "127.0.0.1");

        assertEquals(loanId, response.loanId());
        assertEquals(LoanRecoveryActionType.CONTACT_ATTEMPT, response.actionType());
        assertEquals("Spoke to customer", response.notes());
        verify(auditLogService).logAction(eq("staff-1"), eq("LOAN_RECOVERY_ACTION_RECORDED"),
                eq("LOAN"), eq(loanId), anyString(), eq("127.0.0.1"));
    }

    @Test
    void recordRecoveryAction_shouldRejectInactiveOrNonStaffUser() {
        User customerActor = new User("customer-actor", "customer-actor@example.com");
        customerActor.setId(UUID.randomUUID());
        customerActor.setRole("CUSTOMER");
        customerActor.setStatus("ACTIVE");
        when(userRepository.findByKeycloakSubject("customer-actor"))
                .thenReturn(Optional.of(customerActor));

        assertThrows(org.bank.bms.exception.AccessDeniedException.class,
                () -> service.recordRecoveryAction(loanId,
                        new org.bank.bms.loan.dto.RecoveryActionRequestDto(
                                LoanRecoveryActionType.NOTE, "Note", null),
                        "customer-actor", "127.0.0.1"));
        verifyNoInteractions(loanRepository, recoveryRepository);
    }

    @Test
    void confirmDefault_shouldMarkLoanDefaultedAfterReviewPeriod() {
        User staff = new User("staff-2", "staff2@example.com");
        staff.setId(UUID.randomUUID());
        staff.setRole("BANK_STAFF");
        staff.setStatus("ACTIVE");
        loan.setStatus(LoanStatus.ACTIVE);
        schedule.setDueDate(LocalDate.now(java.time.ZoneId.of("Asia/Kolkata")).minusDays(100));
        when(userRepository.findByKeycloakSubject("staff-2")).thenReturn(Optional.of(staff));
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        when(scheduleRepository.findByLoanIdOrderByEmiNumberAscForUpdate(loanId))
                .thenReturn(List.of(schedule));
        when(chargeRepository.findByRepaymentScheduleId(schedule.getId()))
                .thenReturn(Optional.empty());
        when(chargeRepository.save(any(LoanLatePaymentCharge.class))).thenAnswer(invocation -> {
            LoanLatePaymentCharge charge = invocation.getArgument(0);
            charge.setId(UUID.randomUUID());
            return charge;
        });
        when(loanRepository.save(loan)).thenReturn(loan);
        when(scheduleRepository.findUnpaidSchedulesDueBefore(eq(loanId), any(LocalDate.class)))
                .thenReturn(List.of(schedule));

        var summary = service.confirmDefault(loanId,
                new org.bank.bms.loan.dto.DefaultLoanRequestDto("Repeated missed payments"),
                "staff-2", "127.0.0.1");

        assertEquals(LoanStatus.DEFAULTED, loan.getStatus());
        assertEquals("DEFAULT_REVIEW_ELIGIBLE", summary.delinquencyStage());
        assertEquals(RepaymentScheduleStatus.OVERDUE, schedule.getStatus());
        verify(recoveryRepository).save(argThat(action ->
                action.getActionType() == LoanRecoveryActionType.DEFAULT_CONFIRMED));
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void detectOverdueInstallments_shouldMarkPastDueScheduleAndAssessPercentageFee() {
        when(scheduleRepository.findPendingSchedulesDueBeforeForUpdate(any(LocalDate.class)))
                .thenReturn(List.of(schedule));
        when(chargeRepository.findByRepaymentScheduleId(schedule.getId()))
                .thenReturn(Optional.empty());
        when(scheduleRepository.findOverdueSchedulesWithoutLateCharge())
                .thenReturn(List.of());

        service.detectOverdueInstallments();

        assertEquals(RepaymentScheduleStatus.OVERDUE, schedule.getStatus());
        verify(scheduleRepository).saveAll(List.of(schedule));
        verify(chargeRepository).saveAll(argThat(charges -> {
            java.util.Iterator<LoanLatePaymentCharge> iterator = charges.iterator();
            if (!iterator.hasNext()) return false;
            LoanLatePaymentCharge charge = iterator.next();
            return !iterator.hasNext()
                    && charge.getChargePercentage().compareTo(new BigDecimal("2.00")) == 0
                    && charge.getAmount().compareTo(new BigDecimal("100.00")) == 0
                    && charge.getStatus() == LatePaymentChargeStatus.OUTSTANDING;
        }));
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void detectOverdueInstallments_shouldNotCreateDuplicateCharge() {
        when(scheduleRepository.findPendingSchedulesDueBeforeForUpdate(any(LocalDate.class)))
                .thenReturn(List.of(schedule));
        LoanLatePaymentCharge existing = new LoanLatePaymentCharge();
        when(chargeRepository.findByRepaymentScheduleId(schedule.getId()))
                .thenReturn(Optional.of(existing));
        when(scheduleRepository.findOverdueSchedulesWithoutLateCharge())
                .thenReturn(List.of());

        service.detectOverdueInstallments();

        verify(chargeRepository, never()).saveAll(anyList());
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void detectOverdueInstallments_shouldDoNothingWhenNoSchedulesArePastDue() {
        when(scheduleRepository.findPendingSchedulesDueBeforeForUpdate(any(LocalDate.class)))
                .thenReturn(List.of());

        when(scheduleRepository.findOverdueSchedulesWithoutLateCharge())
                .thenReturn(List.of());

        service.detectOverdueInstallments();

        // Service calls saveAll even when the list is empty.
        verify(scheduleRepository).saveAll(Collections.emptyList());

        // No late payment charges should be created.
        verify(chargeRepository, never()).saveAll(anyList());

        // No notification should be published.
        verifyNoInteractions(eventPublisher);
    }
}
