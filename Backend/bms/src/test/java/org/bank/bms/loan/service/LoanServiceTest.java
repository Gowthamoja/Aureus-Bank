package org.bank.bms.loan.service;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.loan.dto.ApplyLoanRequestDto;
import org.bank.bms.loan.dto.LoanResponseDto;
import org.bank.bms.loan.dto.LoanStaffApplicationDetailsDto;
import org.bank.bms.loan.dto.LoanStaffApplicationSummaryDto;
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
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.domain.Specification;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class LoanServiceTest {

    @Mock private LoanRepository loanRepository;
    @Mock private UserRepository userRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private LoanCalculationService loanCalculationService;
    @Mock private TransactionService transactionService;
    @Mock private LoanRepaymentRepository loanRepaymentRepository;
    @Mock private LoanLatePaymentChargeRepository loanLatePaymentChargeRepository;
    @Mock private LoanRepaymentScheduleService loanRepaymentScheduleService;
    @Mock private AuditLogService auditLogService;
    @Mock private ApplicationEventPublisher eventPublisher;

    private LoanService service;
    private User user;
    private Customer customer;
    private Account account;

    @BeforeEach
    void setUp() {
        service = new LoanService(
                loanRepository,
                userRepository,
                customerRepository,
                accountRepository,
                loanCalculationService,
                transactionService,
                loanRepaymentRepository,
                loanLatePaymentChargeRepository,
                loanRepaymentScheduleService,
                auditLogService,
                eventPublisher
        );

        user = new User("customer-subject", "customer@example.com");
        user.setId(UUID.randomUUID());
        customer = new Customer(user, "Test", "Customer", null,
                "9876543210", "Test Street", "Hyderabad", "500001");
        customer.setId(UUID.randomUUID());

        account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(customer);
        account.setAccountNumber("123456789012");
        account.setAccountType(AccountType.SAVINGS);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");
        account.setBalance(BigDecimal.ZERO);
    }

    @Test
    void applyForLoan_shouldCreateApplicationForActiveCustomerAndAccount() {
        UUID loanId = UUID.randomUUID();
        when(userRepository.findByKeycloakSubject("customer-subject"))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUserId(user.getId()))
                .thenReturn(Optional.of(customer));
        when(accountRepository.findById(account.getId()))
                .thenReturn(Optional.of(account));
        when(loanRepository.saveAndFlush(any(Loan.class))).thenAnswer(invocation -> {
            Loan loan = invocation.getArgument(0);
            loan.setId(loanId);
            return loan;
        });

        ApplyLoanRequestDto request = new ApplyLoanRequestDto(
                LoanType.PERSONAL,
                account.getId(),
                new BigDecimal("50000.00"),
                12,
                "Education expenses"
        );

        LoanResponseDto response = service.applyForLoan(
                "customer-subject", request, "127.0.0.1"
        );

        assertEquals(loanId, response.id());
        assertEquals(LoanStatus.APPLIED, response.status());
        assertEquals(new BigDecimal("50000.00"), response.requestedAmount());
        assertEquals(BigDecimal.ZERO, response.outstandingAmount());

        ArgumentCaptor<Loan> loanCaptor = ArgumentCaptor.forClass(Loan.class);
        verify(loanRepository).saveAndFlush(loanCaptor.capture());
        assertEquals(customer, loanCaptor.getValue().getCustomer());
        assertEquals(account, loanCaptor.getValue().getDisbursementAccount());
        assertNull(loanCaptor.getValue().getApprovedAmount());
        verify(auditLogService).logAction(
                eq("customer-subject"), eq("LOAN_APPLIED"), eq("LOAN"),
                eq(loanId), anyString(), eq("127.0.0.1")
        );
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void applyForLoan_shouldRejectInactiveCustomer() {
        user.setStatus("INACTIVE");
        when(userRepository.findByKeycloakSubject("customer-subject"))
                .thenReturn(Optional.of(user));

        ApplyLoanRequestDto request = validRequest();

        assertThrows(AccessDeniedException.class,
                () -> service.applyForLoan("customer-subject", request, "127.0.0.1"));
        verifyNoInteractions(customerRepository, accountRepository, loanRepository);
    }

    @Test
    void applyForLoan_shouldRejectNonActiveAccount() {
        account.setStatus(AccountStatus.PENDING);
        when(userRepository.findByKeycloakSubject("customer-subject"))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUserId(user.getId()))
                .thenReturn(Optional.of(customer));
        when(accountRepository.findById(account.getId()))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalStateException.class,
                () -> service.applyForLoan("customer-subject", validRequest(), "127.0.0.1"));
        verify(loanRepository, never()).saveAndFlush(any());
    }

    @Test
    void startLoanReview_shouldMoveAppliedLoanIntoReviewAndNotifyCustomer() {
        Loan loan = new Loan();
        UUID loanId = UUID.randomUUID();
        loan.setId(loanId);
        loan.setCustomer(customer);
        loan.setDisbursementAccount(account);
        loan.setLoanType(LoanType.PERSONAL);
        loan.setRequestedAmount(new BigDecimal("50000.00"));
        loan.setTenureMonths(12);
        loan.setStatus(LoanStatus.APPLIED);

        when(loanRepository.findByIdForUpdate(loanId)).thenReturn(Optional.of(loan));
        when(loanRepository.save(loan)).thenReturn(loan);

        LoanResponseDto response = service.startLoanReview(
                loanId, "staff-subject", "127.0.0.1"
        );

        assertEquals(LoanStatus.UNDER_REVIEW, response.status());
        verify(auditLogService).logAction(
                eq("staff-subject"), eq("LOAN_REVIEW_STARTED"), eq("LOAN"),
                eq(loanId), anyString(), eq("127.0.0.1")
        );
        verify(eventPublisher).publishEvent(any(NotificationRequestedEvent.class));
    }

    @Test
    void startLoanReview_shouldRejectApplicationAlreadyInReview() {
        Loan loan = new Loan();
        loan.setId(UUID.randomUUID());
        loan.setStatus(LoanStatus.UNDER_REVIEW);
        when(loanRepository.findByIdForUpdate(loan.getId())).thenReturn(Optional.of(loan));

        assertThrows(IllegalStateException.class,
                () -> service.startLoanReview(loan.getId(), "staff-subject", "127.0.0.1"));
        verify(loanRepository, never()).save(any(Loan.class));
        verifyNoInteractions(auditLogService, eventPublisher);
    }

    @Test
    void getStaffLoanApplications_shouldReturnPagedApplicationSummaries() {
        Loan loan = new Loan();
        loan.setId(UUID.randomUUID());
        loan.setCustomer(customer);
        loan.setDisbursementAccount(account);
        loan.setLoanType(LoanType.PERSONAL);
        loan.setRequestedAmount(new BigDecimal("50000.00"));
        loan.setTenureMonths(12);
        loan.setStatus(LoanStatus.APPLIED);

        when(loanRepository.findAll(
                org.mockito.ArgumentMatchers.<Specification<Loan>>any(),
                any(Pageable.class)
        )).thenReturn(new PageImpl<>(java.util.List.of(loan), PageRequest.of(0, 10), 1));

        var result = service.getStaffLoanApplications(null, "test", 0, 10);

        assertEquals(1, result.getTotalElements());
        LoanStaffApplicationSummaryDto summary = result.getContent().get(0);
        assertEquals(loan.getId(), summary.id());
        assertEquals("Test Customer", summary.customerName());
        assertEquals(LoanStatus.APPLIED, summary.status());
    }

    @Test
    void getStaffLoanApplications_shouldRejectInvalidPageSize() {
        assertThrows(IllegalArgumentException.class,
                () -> service.getStaffLoanApplications(null, null, 0, 100));
        verifyNoInteractions(loanRepository);
    }

    @Test
    void getStaffLoanApplication_shouldAuditAccessAndReturnMaskedAccountDetails() {
        Loan loan = new Loan();
        UUID loanId = UUID.randomUUID();
        loan.setId(loanId);
        loan.setCustomer(customer);
        loan.setDisbursementAccount(account);
        loan.setLoanType(LoanType.PERSONAL);
        loan.setRequestedAmount(new BigDecimal("50000.00"));
        loan.setTenureMonths(12);
        loan.setStatus(LoanStatus.APPLIED);

        when(loanRepository.findStaffApplicationById(loanId)).thenReturn(Optional.of(loan));

        LoanStaffApplicationDetailsDto details = service.getStaffLoanApplication(
                loanId, "staff-subject", "127.0.0.1"
        );

        assertEquals("Test Customer", details.customerName());
        assertEquals("customer@example.com", details.customerEmail());
        assertEquals("••••••••9012", details.maskedDisbursementAccountNumber());
        verify(auditLogService).logAction(
                eq("staff-subject"),
                eq("LOAN_APPLICATION_VIEWED"),
                eq("LOAN"),
                eq(loanId),
                anyString(),
                eq("127.0.0.1")
        );
    }

    private ApplyLoanRequestDto validRequest() {
        return new ApplyLoanRequestDto(
                LoanType.PERSONAL, account.getId(),
                new BigDecimal("50000.00"), 12, "Education expenses"
        );
    }
}
