package org.bank.bms.loan.service;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.loan.dto.LoanReviewRequestDto;
import org.bank.bms.loan.dto.LoanResponseDto;
import org.bank.bms.loan.entity.Loan;
import org.bank.bms.loan.entity.LoanStatus;
import org.bank.bms.loan.entity.LoanType;
import org.bank.bms.loan.repository.LoanLatePaymentChargeRepository;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.loan.repository.LoanRepaymentRepository;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.transaction.service.TransactionService;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanServiceWorkflowTest {
    @Mock LoanRepository loanRepository;
    @Mock UserRepository userRepository;
    @Mock CustomerRepository customerRepository;
    @Mock AccountRepository accountRepository;
    @Mock LoanCalculationService calculationService;
    @Mock TransactionService transactionService;
    @Mock LoanRepaymentRepository repaymentRepository;
    @Mock LoanLatePaymentChargeRepository chargeRepository;
    @Mock LoanRepaymentScheduleService scheduleService;
    @Mock AuditLogService auditLogService;
    @Mock ApplicationEventPublisher eventPublisher;

    LoanService service;
    User customerUser;
    Customer customer;
    Account account;
    Loan loan;
    UUID loanId;

    @BeforeEach
    void setUp() {
        service = new LoanService(loanRepository, userRepository, customerRepository,
                accountRepository, calculationService, transactionService,
                repaymentRepository, chargeRepository, scheduleService,
                auditLogService, eventPublisher);
        customerUser = new User("customer-subject", "customer@example.com");
        customerUser.setId(UUID.randomUUID());
        customer = new Customer(customerUser, "Asha", "Rao", null,
                "9876543210", "Road", "Hyderabad", "500001");
        customer.setId(UUID.randomUUID());
        account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(customer);
        account.setAccountNumber("123456789012");
        account.setAccountType(AccountType.SAVINGS);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");
        account.setBalance(BigDecimal.ZERO);
        loanId = UUID.randomUUID();
        loan = new Loan();
        loan.setId(loanId);
        loan.setCustomer(customer);
        loan.setDisbursementAccount(account);
        loan.setLoanType(LoanType.PERSONAL);
        loan.setRequestedAmount(new BigDecimal("50000.00"));
        loan.setTenureMonths(12);
        loan.setStatus(LoanStatus.APPLIED);
        loan.setOutstandingAmount(BigDecimal.ZERO);
        loan.setAppliedAt(OffsetDateTime.now());
        loan.setCreatedAt(OffsetDateTime.now());
        loan.setUpdatedAt(OffsetDateTime.now());
    }

    @Test
    void reviewLoan_shouldApproveAndCalculateEmi() {
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        when(calculationService.calculateEmi(new BigDecimal("45000.00"),
                new BigDecimal("12.00"), 12)).thenReturn(new BigDecimal("3999.00"));
        when(loanRepository.save(loan)).thenReturn(loan);

        LoanResponseDto response = service.reviewLoan(loanId,
                new LoanReviewRequestDto(true, new BigDecimal("45000.00"),
                        new BigDecimal("12.00"), null), "staff-subject", "127.0.0.1");

        assertEquals(LoanStatus.APPROVED, response.status());
        assertEquals(ZoneOffset.ofHoursMinutes(5, 30), loan.getReviewedAt().getOffset());
        assertEquals(new BigDecimal("45000.00"), loan.getOutstandingAmount());
        assertEquals(new BigDecimal("3999.00"), loan.getEmiAmount());
        verify(auditLogService).logAction(eq("staff-subject"), eq("LOAN_APPROVED"),
                eq("LOAN"), eq(loanId), anyString(), eq("127.0.0.1"));
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void reviewLoan_shouldRejectAndStoreReason() {
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        LoanResponseDto response = service.reviewLoan(loanId,
                new LoanReviewRequestDto(false, null, null, "Insufficient eligibility"),
                "staff-subject", "127.0.0.1");

        assertEquals(LoanStatus.REJECTED, response.status());
        assertEquals("Insufficient eligibility", loan.getRejectionReason());
        verify(calculationService, never()).calculateEmi(any(), any(), anyInt());
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void reviewLoan_shouldRejectApprovalWithoutApprovedAmount() {
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        assertThrows(RuntimeException.class, () -> service.reviewLoan(loanId,
                new LoanReviewRequestDto(true, null, new BigDecimal("12.00"), null),
                "staff-subject", "127.0.0.1"));
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void reviewLoan_shouldRejectAmountAboveRequestedAmount() {
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        assertThrows(RuntimeException.class, () -> service.reviewLoan(loanId,
                new LoanReviewRequestDto(true, new BigDecimal("50001.00"),
                        new BigDecimal("12.00"), null), "staff-subject", "127.0.0.1"));
        verify(calculationService, never()).calculateEmi(any(), any(), anyInt());
    }

    @Test
    void reviewLoan_shouldRequireRejectionReason() {
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        assertThrows(RuntimeException.class, () -> service.reviewLoan(loanId,
                new LoanReviewRequestDto(false, null, null, "  "),
                "staff-subject", "127.0.0.1"));
        verify(loanRepository, never()).save(any(Loan.class));
    }

    @Test
    void reviewLoan_shouldRejectAlreadyReviewedLoan() {
        loan.setStatus(LoanStatus.APPROVED);
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        assertThrows(RuntimeException.class, () -> service.reviewLoan(loanId,
                new LoanReviewRequestDto(true, new BigDecimal("40000.00"),
                        new BigDecimal("10.00"), null), "staff-subject", "127.0.0.1"));
        verifyNoInteractions(calculationService);
    }

    @Test
    void disburseLoan_shouldDisburseApprovedLoanAndGenerateSchedule() {
        loan.setStatus(LoanStatus.APPROVED);
        loan.setApprovedAmount(new BigDecimal("45000.00"));
        loan.setAnnualInterestRate(new BigDecimal("12.00"));
        loan.setEmiAmount(new BigDecimal("3999.00"));
        loan.setOutstandingAmount(new BigDecimal("45000.00"));
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        LoanResponseDto response = service.disburseLoan(loanId, "staff-subject", "127.0.0.1");

        assertEquals(LoanStatus.DISBURSED, response.status());
        assertNotNull(loan.getDisbursedAt());
        assertEquals(ZoneOffset.ofHoursMinutes(5, 30), loan.getDisbursedAt().getOffset());
        verify(transactionService).disburseLoan(loan, "staff-subject");
        verify(scheduleService).generateSchedule(loan);
        verify(auditLogService).logAction(eq("staff-subject"), eq("LOAN_DISBURSED"),
                eq("LOAN"), eq(loanId), anyString(), eq("127.0.0.1"));
    }

    @Test
    void disburseLoan_shouldRejectLoanThatIsNotApproved() {
        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        assertThrows(RuntimeException.class,
                () -> service.disburseLoan(loanId, "staff-subject", "127.0.0.1"));
        verifyNoInteractions(transactionService, scheduleService);
    }
}
