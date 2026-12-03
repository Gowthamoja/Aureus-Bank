package org.bank.bms.fraud.service;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.compliance.event.TransactionCompletedEvent;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.fraud.dto.FraudReviewResponseDto;
import org.bank.bms.fraud.dto.FraudInvestigationDetailsDto;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.transaction.entity.BankLedgerAccount;
import org.bank.bms.transaction.entity.LedgerEntry;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.repository.BankLedgerAccountRepository;
import org.bank.bms.transaction.repository.IdempotencyRecordRepository;
import org.bank.bms.transaction.repository.LedgerEntryRepository;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class FraudReviewServiceTest {

    @Mock private TransactionRepository transactionRepository;
    @Mock private AccountRepository accountRepository;
    @Mock private LedgerEntryRepository ledgerEntryRepository;
    @Mock private BankLedgerAccountRepository bankLedgerAccountRepository;
    @Mock private IdempotencyRecordRepository idempotencyRecordRepository;
    @Mock private AuditLogService auditLogService;
    @Mock private org.springframework.context.ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private FraudReviewService service;

    private UUID transactionId;

    @BeforeEach
    void setUp() {
        transactionId = UUID.randomUUID();
    }

    @Test
    void getPendingReviewQueue_shouldRequestOnlyPendingHoldTransactionsAndMapResults() {
        Transaction transaction = transaction(TransactionType.WITHDRAWAL);
        Pageable pageable = PageRequest.of(0, 10);
        Page<Transaction> transactions = new PageImpl<>(List.of(transaction));
        when(transactionRepository.findByFraudStatusAndStatus(
                FraudStatus.HOLD, TransactionStatus.PENDING, pageable
        )).thenReturn(transactions);

        Page<FraudReviewResponseDto> result = service.getPendingReviewQueue(pageable);

        assertThat(result.getContent()).hasSize(1);
        assertThat(result.getContent().get(0).transactionType()).isEqualTo(TransactionType.WITHDRAWAL);
        assertThat(result.getContent().get(0).fraudStatus()).isEqualTo(FraudStatus.HOLD);
        assertThat(result.getContent().get(0).transactionStatus()).isEqualTo(TransactionStatus.PENDING);
    }

    @Test
    void getInvestigationDetails_shouldReturnSourceAccountHolderContactAndAuditAccess() {
        User user = user();
        Customer customer = customer(user);
        customer.setPhone("+919876543210");
        Account sourceAccount = account(
                "123456789012", customer, new BigDecimal("9000.00")
        );
        Transaction transaction = transaction(TransactionType.TRANSFER);
        transaction.setFromAccount(sourceAccount);

        when(transactionRepository.findForFraudInvestigation(transactionId))
                .thenReturn(Optional.of(transaction));

        FraudInvestigationDetailsDto result = service.getInvestigationDetails(
                transactionId, "staff-subject", "10.0.0.5"
        );

        assertThat(result.transactionId()).isEqualTo(transactionId);
        assertThat(result.transactionType()).isEqualTo(TransactionType.TRANSFER);
        assertThat(result.sourceAccountNumber()).isEqualTo("123456789012");
        assertThat(result.sourceAccountHolderName()).isEqualTo("Fraud Test");
        assertThat(result.sourceAccountHolderPhone()).isEqualTo("+919876543210");
        assertThat(result.sourceAccountHolderEmail()).isEqualTo("fraud-customer@example.com");

        verify(auditLogService).logAction(
                eq("staff-subject"),
                eq("FRAUD_INVESTIGATION_DETAILS_VIEWED"),
                eq("TRANSACTION"),
                eq(transactionId),
                contains("registered contact information"),
                eq("10.0.0.5")
        );
    }

    @Test
    void getInvestigationDetails_shouldNotExposeDestinationOwnerForDeposit() {
        User user = user();
        Account destinationAccount = account(
                "123456789013", customer(user), new BigDecimal("9000.00")
        );
        Transaction transaction = transaction(TransactionType.DEPOSIT);
        transaction.setToAccount(destinationAccount);

        when(transactionRepository.findForFraudInvestigation(transactionId))
                .thenReturn(Optional.of(transaction));

        FraudInvestigationDetailsDto result = service.getInvestigationDetails(
                transactionId, "staff-subject", "10.0.0.5"
        );

        assertThat(result.sourceAccountNumber()).isNull();
        assertThat(result.sourceAccountHolderName()).isNull();
        assertThat(result.sourceAccountHolderPhone()).isNull();
        assertThat(result.sourceAccountHolderEmail()).isNull();
        verify(auditLogService).logAction(
                eq("staff-subject"),
                eq("FRAUD_INVESTIGATION_DETAILS_VIEWED"),
                eq("TRANSACTION"),
                eq(transactionId),
                contains("no outgoing customer source account"),
                eq("10.0.0.5")
        );
    }

    @Test
    void getInvestigationDetails_shouldRejectTransactionsOutsidePendingHoldQueue() {
        Transaction transaction = transaction(TransactionType.WITHDRAWAL);
        transaction.setStatus(TransactionStatus.COMPLETED);
        when(transactionRepository.findForFraudInvestigation(transactionId))
                .thenReturn(Optional.of(transaction));

        assertThrows(IllegalStateException.class, () ->
                service.getInvestigationDetails(
                        transactionId, "staff-subject", "10.0.0.5"
                ));

        verifyNoInteractions(auditLogService);
    }

    @Test
    void approveTransaction_shouldThrowWhenTransactionDoesNotExist() {
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.approveTransaction(transactionId, "staff-1", "127.0.0.1"));

        verifyNoInteractions(accountRepository, ledgerEntryRepository, eventPublisher, auditLogService);
    }

    @Test
    void approveTransaction_shouldRejectTransactionsNotOnHold() {
        Transaction transaction = transaction(TransactionType.DEPOSIT);
        transaction.setFraudStatus(FraudStatus.REVIEW);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));

        assertThrows(IllegalStateException.class,
                () -> service.approveTransaction(transactionId, "staff-1", "127.0.0.1"));

        verify(transactionRepository, never()).save(any());
        verifyNoInteractions(accountRepository, ledgerEntryRepository, eventPublisher);
    }

    @Test
    void approveTransaction_shouldRejectTransactionsNotPending() {
        Transaction transaction = transaction(TransactionType.DEPOSIT);
        transaction.setStatus(TransactionStatus.COMPLETED);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));

        assertThrows(IllegalStateException.class,
                () -> service.approveTransaction(transactionId, "staff-1", "127.0.0.1"));

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void approveTransaction_shouldRejectNonPositiveAmount() {
        Transaction transaction = transaction(TransactionType.DEPOSIT);
        transaction.setAmount(BigDecimal.ZERO);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));

        assertThrows(IllegalStateException.class,
                () -> service.approveTransaction(transactionId, "staff-1", "127.0.0.1"));

        verifyNoInteractions(accountRepository, ledgerEntryRepository);
    }

    @Test
    void approveTransaction_shouldRejectUnsupportedTransactionType() {
        Transaction transaction = transaction(TransactionType.LOAN_REPAYMENT);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));

        assertThrows(IllegalStateException.class,
                () -> service.approveTransaction(transactionId, "staff-1", "127.0.0.1"));

        verifyNoInteractions(accountRepository, ledgerEntryRepository);
    }

    @Test
    void approveTransaction_shouldCompleteHeldDepositAndCreateLedgerEntries() {
        User user = user();
        Customer customer = customer(user);
        Account account = account("FRAUD-DEST-001", customer, new BigDecimal("500.00"));
        Transaction transaction = transaction(TransactionType.DEPOSIT);
        transaction.setToAccount(account);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        when(accountRepository.findByAccountNumberForUpdate(account.getAccountNumber())).thenReturn(Optional.of(account));
        BankLedgerAccount cashAccount = new BankLedgerAccount();
        cashAccount.setAccountCode("CASH_IN_HAND");
        when(bankLedgerAccountRepository.findByAccountCode("CASH_IN_HAND")).thenReturn(Optional.of(cashAccount));
        when(transactionRepository.save(transaction)).thenReturn(transaction);
        when(idempotencyRecordRepository.findByTransactionId(transactionId)).thenReturn(Optional.empty());

        FraudReviewResponseDto result = service.approveTransaction(transactionId, "staff-1", "10.0.0.1");

        assertThat(result.transactionStatus()).isEqualTo(TransactionStatus.COMPLETED);
        assertThat(result.fraudStatus()).isEqualTo(FraudStatus.HOLD);
        assertThat(account.getBalance()).isEqualByComparingTo("1500.00");
        assertThat(transaction.getCompletedAt()).isNotNull();
        verify(ledgerEntryRepository, times(2)).save(any(LedgerEntry.class));
        verify(auditLogService).logAction(
                eq("staff-1"), eq("FRAUD_HOLD_APPROVED"), eq("TRANSACTION"),
                eq(transactionId), contains("deposit"), eq("10.0.0.1")
        );
        ArgumentCaptor<TransactionCompletedEvent> completionEventCaptor =
                ArgumentCaptor.forClass(TransactionCompletedEvent.class);
        ArgumentCaptor<NotificationRequestedEvent> notificationEventCaptor =
                ArgumentCaptor.forClass(NotificationRequestedEvent.class);

        // ApplicationEventPublisher has overloaded publishEvent methods.
        // These event records use the publishEvent(Object) overload.
        verify(eventPublisher).publishEvent(completionEventCaptor.capture());
        verify(eventPublisher).publishEvent(notificationEventCaptor.capture());

        assertThat(completionEventCaptor.getValue().transactionId()).isEqualTo(transactionId);
        assertThat(notificationEventCaptor.getValue().userId()).isEqualTo(user.getId());
        assertThat(notificationEventCaptor.getValue().title()).isEqualTo("Transaction Approved");
        assertThat(notificationEventCaptor.getValue().message())
                .contains("deposit", "INR 1000.00");
    }

    @Test
    void rejectTransaction_shouldThrowWhenTransactionDoesNotExist() {
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,
                () -> service.rejectTransaction(transactionId, "staff-1", "reason", "127.0.0.1"));

        verifyNoInteractions(accountRepository, ledgerEntryRepository, eventPublisher, auditLogService);
    }

    @Test
    void rejectTransaction_shouldRejectTransactionsNotOnHold() {
        Transaction transaction = transaction(TransactionType.WITHDRAWAL);
        transaction.setFraudStatus(FraudStatus.PASS);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));

        assertThrows(IllegalStateException.class,
                () -> service.rejectTransaction(transactionId, "staff-1", "reason", "127.0.0.1"));

        verify(transactionRepository, never()).save(any());
    }

    @Test
    void rejectTransaction_shouldMarkTransactionFailedAndRecordAuditAndNotification() {
        User user = user();
        Customer customer = customer(user);
        Account account = account("FRAUD-SOURCE-001", customer, new BigDecimal("900.00"));
        Transaction transaction = transaction(TransactionType.WITHDRAWAL);
        transaction.setFromAccount(account);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        when(transactionRepository.save(transaction)).thenReturn(transaction);
        when(idempotencyRecordRepository.findByTransactionId(transactionId)).thenReturn(Optional.empty());

        FraudReviewResponseDto result = service.rejectTransaction(
                transactionId, "staff-2", "  Suspicious pattern  ", "10.0.0.2"
        );

        assertThat(result.transactionStatus()).isEqualTo(TransactionStatus.FAILED);
        assertThat(result.fraudStatus()).isEqualTo(FraudStatus.HOLD);
        assertThat(account.getBalance()).isEqualByComparingTo("900.00");
        verifyNoInteractions(ledgerEntryRepository);
        verify(auditLogService).logAction(
                eq("staff-2"), eq("FRAUD_HOLD_REJECTED"), eq("TRANSACTION"),
                eq(transactionId), contains("Suspicious pattern"), eq("10.0.0.2")
        );
        ArgumentCaptor<Object> eventCaptor = ArgumentCaptor.forClass(Object.class);
        verify(eventPublisher).publishEvent(eventCaptor.capture());
        assertThat(eventCaptor.getValue()).isInstanceOf(NotificationRequestedEvent.class);
        assertThat(((NotificationRequestedEvent) eventCaptor.getValue()).userId()).isEqualTo(user.getId());
    }

    @Test
    void rejectTransaction_shouldUseDefaultReasonWhenReasonIsBlank() {
        User user = user();
        Account account = account("FRAUD-SOURCE-002", customer(user), new BigDecimal("900.00"));
        Transaction transaction = transaction(TransactionType.WITHDRAWAL);
        transaction.setFromAccount(account);
        when(transactionRepository.findByIdForUpdate(transactionId)).thenReturn(Optional.of(transaction));
        when(transactionRepository.save(transaction)).thenReturn(transaction);
        when(idempotencyRecordRepository.findByTransactionId(transactionId)).thenReturn(Optional.empty());

        service.rejectTransaction(transactionId, "staff-2", "  ", "10.0.0.2");

        verify(auditLogService).logAction(
                eq("staff-2"), eq("FRAUD_HOLD_REJECTED"), eq("TRANSACTION"),
                eq(transactionId), contains("No reason provided"), eq("10.0.0.2")
        );
    }

    private Transaction transaction(TransactionType type) {
        Transaction transaction = new Transaction();
        transaction.setId(transactionId);
        transaction.setTransactionType(type);
        transaction.setAmount(new BigDecimal("1000.00"));
        transaction.setFraudScore(70);
        transaction.setFraudStatus(FraudStatus.HOLD);
        transaction.setStatus(TransactionStatus.PENDING);
        transaction.setFraudReasons(List.of("High transaction risk"));
        return transaction;
    }

    private User user() {
        User user = new User("fraud-staff-subject", "fraud-customer@example.com");
        user.setId(UUID.randomUUID());
        return user;
    }

    private Customer customer(User user) {
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(user);
        customer.setFirstName("Fraud");
        customer.setLastName("Test");
        return customer;
    }

    private Account account(String number, Customer customer, BigDecimal balance) {
        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(customer);
        account.setAccountNumber(number);
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(balance);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");
        return account;
    }
}
