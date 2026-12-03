package org.bank.bms.transaction.service;

import jakarta.persistence.EntityManager;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.fraud.dto.FraudEvaluationResultDto;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.fraud.service.FraudDetectionService;
import org.bank.bms.loan.repository.LoanLatePaymentChargeRepository;
import org.bank.bms.loan.repository.LoanRepaymentRepository;
import org.bank.bms.loan.repository.LoanRepaymentScheduleRepository;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.transaction.dto.DepositRequestDto;
import org.bank.bms.transaction.dto.DepositResponseDto;
import org.bank.bms.transaction.dto.TransferRequestDto;
import org.bank.bms.transaction.dto.TransferResponseDto;
import org.bank.bms.transaction.dto.WithdrawalRequestDto;
import org.bank.bms.transaction.dto.WithdrawalResponseDto;
import org.bank.bms.transaction.entity.BankLedgerAccount;
import org.bank.bms.transaction.entity.IdempotencyRecord;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.repository.BankLedgerAccountRepository;
import org.bank.bms.transaction.repository.IdempotencyRecordRepository;
import org.bank.bms.transaction.repository.LedgerEntryRepository;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.transaction.repository.StaffWithdrawalVerificationRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.bank.bms.user.service.TransactionPinService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TransactionServiceTest {

    @Mock private AccountRepository accountRepository;
    @Mock private TransactionRepository transactionRepository;
    @Mock private StaffWithdrawalVerificationRepository staffWithdrawalVerificationRepository;
    @Mock private LedgerEntryRepository ledgerEntryRepository;
    @Mock private UserRepository userRepository;
    @Mock private CustomerRepository customerRepository;
    @Mock private EmployeeRepository employeeRepository;
    @Mock private BankLedgerAccountRepository bankLedgerAccountRepository;
    @Mock private IdempotencyRecordRepository idempotencyRecordRepository;
    @Mock private EntityManager entityManager;
    @Mock private LoanRepaymentRepository loanRepaymentRepository;
    @Mock private LoanRepository loanRepository;
    @Mock private LoanRepaymentScheduleRepository loanRepaymentScheduleRepository;
    @Mock private LoanLatePaymentChargeRepository loanLatePaymentChargeRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private ApplicationEventPublisher eventPublisher;
    @Mock private FraudDetectionService fraudDetectionService;
    @Mock private TransactionPinService transactionPinService;

    private TransactionService transactionService;
    private FraudEvaluationResultDto passedFraudResult;

    @BeforeEach
    void setUp() {
        // Mockito cannot supply the @Value constructor argument. Construct the
        // service explicitly so the test uses a valid late-fee percentage.
        transactionService = new TransactionService(
                accountRepository,
                transactionRepository,
                staffWithdrawalVerificationRepository,
                ledgerEntryRepository,
                userRepository,
                customerRepository,
                employeeRepository,
                bankLedgerAccountRepository,
                idempotencyRecordRepository,
                entityManager,
                loanRepaymentRepository,
                loanRepository,
                loanRepaymentScheduleRepository,
                loanLatePaymentChargeRepository,
                auditLogService,
                eventPublisher,
                fraudDetectionService,
                transactionPinService,
                new BigDecimal("2.00")
        );

        passedFraudResult = new FraudEvaluationResultDto(
                0,
                FraudStatus.PASS,
                List.of()
        );
    }

    @Test
    void depositMoney_shouldDepositAmount_whenAccountIsActive() {
        UUID userId = UUID.randomUUID();
        User user = new User("keycloak-subject", "test@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(user);

        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(customer);
        account.setAccountNumber("1234567890");
        account.setBalance(new BigDecimal("1000.00"));
        account.setStatus(AccountStatus.ACTIVE);

        BankLedgerAccount cashAccount = new BankLedgerAccount();
        cashAccount.setId(UUID.randomUUID());
        cashAccount.setAccountCode("CASH_IN_HAND");

        IdempotencyRecord idempotencyRecord = new IdempotencyRecord();
        idempotencyRecord.setUserId(userId);
        idempotencyRecord.setIdempotencyKey("deposit-key-001");
        idempotencyRecord.setOperationType("DEPOSIT");
        idempotencyRecord.setStatus("PROCESSING");

        DepositRequestDto request = new DepositRequestDto(
                "1234567890",
                new BigDecimal("500.00")
        );

        when(userRepository.findByKeycloakSubject("keycloak-subject"))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));
        when(idempotencyRecordRepository.insertIfAbsent(
                eq(userId), eq("deposit-key-001"), eq("DEPOSIT"), anyString()
        )).thenReturn(1);
        when(accountRepository.findByAccountNumberForUpdate("1234567890"))
                .thenReturn(Optional.of(account));
        when(bankLedgerAccountRepository.findByAccountCode("CASH_IN_HAND"))
                .thenReturn(Optional.of(cashAccount));
        when(idempotencyRecordRepository.findByUserIdAndOperationTypeAndIdempotencyKey(
                userId, "DEPOSIT", "deposit-key-001"
        )).thenReturn(Optional.of(idempotencyRecord));
        when(transactionRepository.saveAndFlush(any(Transaction.class)))
                .thenAnswer(invocation -> {
                    Transaction transaction = invocation.getArgument(0);
                    transaction.setId(UUID.randomUUID());
                    return transaction;
                });

        when(fraudDetectionService.evaluateTransaction(any(), any()))
                .thenReturn(passedFraudResult);

        DepositResponseDto response = transactionService.depositMoney(
                request,
                "keycloak-subject",
                "deposit-key-001",
                "127.0.0.1"
        );

        assertEquals(new BigDecimal("1500.00"), account.getBalance());
        assertNotNull(response);
        assertEquals(TransactionStatus.COMPLETED, response.status());
        verify(transactionRepository).saveAndFlush(any(Transaction.class));
    }

    @Test
    void transferMoney_shouldTransferAmount_whenBothAccountsAreActive() {
        UUID userId = UUID.randomUUID();
        User user = new User("keycloak-subject", "test@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");

        Customer senderCustomer = new Customer();
        senderCustomer.setId(UUID.randomUUID());
        senderCustomer.setUser(user);

        Account senderAccount = new Account();
        senderAccount.setId(UUID.randomUUID());
        senderAccount.setCustomer(senderCustomer);
        senderAccount.setAccountNumber("1000000001");
        senderAccount.setBalance(new BigDecimal("1000.00"));
        senderAccount.setStatus(AccountStatus.ACTIVE);
        senderAccount.setCurrency("INR");

        Customer receiverCustomer = new Customer();
        receiverCustomer.setId(UUID.randomUUID());
        receiverCustomer.setUser(new User("rec-sub", "rec@example.com"));

        Account receiverAccount = new Account();
        receiverAccount.setId(UUID.randomUUID());
        receiverAccount.setCustomer(receiverCustomer);
        receiverAccount.setAccountNumber("1000000002");
        receiverAccount.setBalance(new BigDecimal("500.00"));
        receiverAccount.setStatus(AccountStatus.ACTIVE);
        receiverAccount.setCurrency("INR");

        IdempotencyRecord idempotencyRecord = new IdempotencyRecord();
        idempotencyRecord.setUserId(userId);

        TransferRequestDto request = new TransferRequestDto(
                "1000000001",
                "1000000002",
                new BigDecimal("300.00"),
                "123456"
        );

        when(userRepository.findByKeycloakSubject("keycloak-subject"))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(senderCustomer));
        when(idempotencyRecordRepository.insertIfAbsent(
                eq(userId), eq("transfer-key-001"), eq("TRANSFER"), anyString()
        )).thenReturn(1);
        when(accountRepository.findByAccountNumberForUpdate("1000000001"))
                .thenReturn(Optional.of(senderAccount));
        when(accountRepository.findByAccountNumberForUpdate("1000000002"))
                .thenReturn(Optional.of(receiverAccount));
        when(idempotencyRecordRepository.findByUserIdAndOperationTypeAndIdempotencyKey(
                userId, "TRANSFER", "transfer-key-001"
        )).thenReturn(Optional.of(idempotencyRecord));
        when(fraudDetectionService.evaluateTransaction(any(), any()))
                .thenReturn(passedFraudResult);
        doNothing().when(transactionPinService).validatePin(any(), any());
        when(transactionRepository.saveAndFlush(any(Transaction.class)))
                .thenAnswer(invocation -> {
                    Transaction transaction = invocation.getArgument(0);
                    transaction.setId(UUID.randomUUID());
                    return transaction;
                });

        TransferResponseDto response = transactionService.transferMoney(
                request,
                "keycloak-subject",
                "transfer-key-001",
                "127.0.0.1"
        );

        assertEquals(new BigDecimal("700.00"), senderAccount.getBalance());
        assertEquals(new BigDecimal("800.00"), receiverAccount.getBalance());
        assertEquals(TransactionStatus.COMPLETED, response.status());
        verify(transactionPinService).validatePin(senderCustomer.getId(), "123456");
        verify(transactionPinService).lockPinStateForTransaction(senderCustomer.getId());
    }

    @Test
    void withdrawMoney_shouldWithdrawAmount_whenAccountIsActiveAndHasSufficientBalance() {
        UUID userId = UUID.randomUUID();
        User user = new User("keycloak-subject", "test@example.com");
        user.setId(userId);
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(user);

        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(customer);
        account.setAccountNumber("1234567890");
        account.setBalance(new BigDecimal("1000.00"));
        account.setStatus(AccountStatus.ACTIVE);

        BankLedgerAccount cashAccount = new BankLedgerAccount();
        cashAccount.setId(UUID.randomUUID());
        cashAccount.setAccountCode("CASH_IN_HAND");

        IdempotencyRecord idempotencyRecord = new IdempotencyRecord();
        idempotencyRecord.setUserId(userId);

        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890",
                new BigDecimal("300.00"),
                "123456"
                , null, null, null, null);

        when(userRepository.findByKeycloakSubject("keycloak-subject"))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));
        when(idempotencyRecordRepository.insertIfAbsent(
                eq(userId), eq("withdraw-key-001"), eq("WITHDRAWAL"), anyString()
        )).thenReturn(1);
        when(accountRepository.findByAccountNumberForUpdate("1234567890"))
                .thenReturn(Optional.of(account));
        when(bankLedgerAccountRepository.findByAccountCode("CASH_IN_HAND"))
                .thenReturn(Optional.of(cashAccount));
        when(idempotencyRecordRepository.findByUserIdAndOperationTypeAndIdempotencyKey(
                userId, "WITHDRAWAL", "withdraw-key-001"
        )).thenReturn(Optional.of(idempotencyRecord));
        when(fraudDetectionService.evaluateTransaction(any(), any()))
                .thenReturn(passedFraudResult);
        doNothing().when(transactionPinService).validatePin(any(), any());
        when(transactionRepository.saveAndFlush(any(Transaction.class)))
                .thenAnswer(invocation -> {
                    Transaction transaction = invocation.getArgument(0);
                    transaction.setId(UUID.randomUUID());
                    return transaction;
                });

        WithdrawalResponseDto response = transactionService.withdrawMoney(
                request,
                "keycloak-subject",
                "withdraw-key-001",
                "127.0.0.1"
        );

        assertEquals(new BigDecimal("700.00"), account.getBalance());
        assertEquals(TransactionStatus.COMPLETED, response.status());
        verify(transactionPinService).validatePin(customer.getId(), "123456");
        verify(transactionPinService).lockPinStateForTransaction(customer.getId());
    }

    @Test
    void withdrawMoney_shouldRequireIdentityVerificationForBankStaff() {
        UUID userId = UUID.randomUUID();
        User staff = new User("staff-subject", "staff@example.com");
        staff.setId(userId);
        staff.setRole("BANK_STAFF");
        staff.setStatus("ACTIVE");

        Employee employee = new Employee();
        employee.setStatus("ACTIVE");

        when(userRepository.findByKeycloakSubject("staff-subject"))
                .thenReturn(Optional.of(staff));
        when(employeeRepository.findByUserId(userId))
                .thenReturn(Optional.of(employee));

        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890",
                new BigDecimal("100.00"),
                null,
                null,
                null,
                null,
                null
        );

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> transactionService.withdrawMoney(
                        request, "staff-subject", "staff-withdraw-001", "127.0.0.1"
                )
        );

        assertTrue(exception.getMessage().contains("identity"));
        verify(idempotencyRecordRepository, never()).insertIfAbsent(
                any(), anyString(), anyString(), anyString()
        );
    }


    @Test
    void withdrawMoney_shouldPersistIdentityVerificationForBankStaffWithdrawal() {
        UUID staffUserId = UUID.randomUUID();
        User staffUser = new User("teller-subject", "teller@example.com");
        staffUser.setId(staffUserId);
        staffUser.setRole("BANK_STAFF");
        staffUser.setStatus("ACTIVE");

        Employee employee = new Employee();
        employee.setId(UUID.randomUUID());
        employee.setStatus("ACTIVE");

        User customerUser = new User("customer-subject", "customer@example.com");
        customerUser.setId(UUID.randomUUID());
        customerUser.setRole("CUSTOMER");
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(customerUser);

        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(customer);
        account.setAccountNumber("1234567890");
        account.setBalance(new BigDecimal("1000.00"));
        account.setStatus(AccountStatus.ACTIVE);

        BankLedgerAccount cashAccount = new BankLedgerAccount();
        cashAccount.setId(UUID.randomUUID());
        cashAccount.setAccountCode("CASH_IN_HAND");

        IdempotencyRecord idempotencyRecord = new IdempotencyRecord();
        idempotencyRecord.setUserId(staffUserId);

        WithdrawalRequestDto request = new WithdrawalRequestDto(
                "1234567890",
                new BigDecimal("300.00"),
                null,
                true,
                org.bank.bms.transaction.entity.StaffVerificationMethod.GOVERNMENT_PHOTO_ID,
                "BRANCH-CASE-1042",
                "Compared the original photo ID with the customer present at the counter."
        );

        when(userRepository.findByKeycloakSubject("teller-subject"))
                .thenReturn(Optional.of(staffUser));
        when(employeeRepository.findByUserId(staffUserId))
                .thenReturn(Optional.of(employee));
        when(idempotencyRecordRepository.insertIfAbsent(
                eq(staffUserId), eq("teller-withdraw-001"), eq("WITHDRAWAL"), anyString()
        )).thenReturn(1);
        when(accountRepository.findByAccountNumberForUpdate("1234567890"))
                .thenReturn(Optional.of(account));
        when(bankLedgerAccountRepository.findByAccountCode("CASH_IN_HAND"))
                .thenReturn(Optional.of(cashAccount));
        when(idempotencyRecordRepository.findByUserIdAndOperationTypeAndIdempotencyKey(
                staffUserId, "WITHDRAWAL", "teller-withdraw-001"
        )).thenReturn(Optional.of(idempotencyRecord));
        when(fraudDetectionService.evaluateTransaction(any(), any()))
                .thenReturn(passedFraudResult);
        when(transactionRepository.saveAndFlush(any(Transaction.class)))
                .thenAnswer(invocation -> {
                    Transaction transaction = invocation.getArgument(0);
                    transaction.setId(UUID.randomUUID());
                    return transaction;
                });

        WithdrawalResponseDto response = transactionService.withdrawMoney(
                request, "teller-subject", "teller-withdraw-001", "127.0.0.1"
        );

        assertEquals(TransactionStatus.COMPLETED, response.status());
        assertEquals(new BigDecimal("700.00"), account.getBalance());
        org.mockito.ArgumentCaptor<org.bank.bms.transaction.entity.StaffWithdrawalVerification> captor =
                org.mockito.ArgumentCaptor.forClass(
                        org.bank.bms.transaction.entity.StaffWithdrawalVerification.class
                );
        verify(staffWithdrawalVerificationRepository).save(captor.capture());
        assertEquals(employee, captor.getValue().getEmployee());
        assertEquals(
                org.bank.bms.transaction.entity.StaffVerificationMethod.GOVERNMENT_PHOTO_ID,
                captor.getValue().getVerificationMethod()
        );
        assertTrue(captor.getValue().isIdentityVerified());
        assertEquals("BRANCH-CASE-1042", captor.getValue().getVerificationReference());
        verify(auditLogService).logAction(
                eq("teller-subject"),
                eq("TELLER_CUSTOMER_IDENTITY_VERIFIED"),
                eq("TRANSACTION"),
                any(UUID.class),
                contains("GOVERNMENT_PHOTO_ID"),
                eq("127.0.0.1")
        );
    }


    @Test
    void getAccountTransactionHistory_shouldAuditBankStaffAccess() {
        UUID staffUserId = UUID.randomUUID();
        User staffUser = new User("history-staff-subject", "staff@example.com");
        staffUser.setId(staffUserId);
        staffUser.setRole("BANK_STAFF");
        staffUser.setStatus("ACTIVE");

        Employee employee = new Employee();
        employee.setStatus("ACTIVE");

        Account account = new Account();
        UUID accountId = UUID.randomUUID();
        account.setId(accountId);
        account.setAccountNumber("123456789012");

        Pageable pageable = PageRequest.of(0, 10);

        when(userRepository.findByKeycloakSubject("history-staff-subject"))
                .thenReturn(Optional.of(staffUser));
        when(accountRepository.findByAccountNumber("123456789012"))
                .thenReturn(Optional.of(account));
        when(employeeRepository.findByUserId(staffUserId))
                .thenReturn(Optional.of(employee));
        when(transactionRepository.findTransactionsByAccountNumber("123456789012", pageable))
                .thenReturn(Page.empty(pageable));

        Page<org.bank.bms.transaction.dto.TransactionHistoryResponseDto> result =
                transactionService.getAccountTransactionHistory(
                        "123456789012",
                        "history-staff-subject",
                        pageable,
                        "127.0.0.1"
                );

        assertTrue(result.isEmpty());
        verify(auditLogService).logAction(
                eq("history-staff-subject"),
                eq("STAFF_ACCOUNT_TRANSACTION_HISTORY_VIEWED"),
                eq("ACCOUNT"),
                eq(accountId),
                contains("9012"),
                eq("127.0.0.1")
        );
    }

}
