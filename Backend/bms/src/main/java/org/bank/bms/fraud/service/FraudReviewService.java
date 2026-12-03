
package org.bank.bms.fraud.service;

import org.bank.bms.compliance.event.TransactionCompletedEvent;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.fraud.dto.FraudReviewResponseDto;
import org.bank.bms.fraud.dto.FraudInvestigationDetailsDto;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.bank.bms.transaction.entity.BankLedgerAccount;
import org.bank.bms.transaction.entity.LedgerEntry;
import org.bank.bms.transaction.entity.LedgerEntryType;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.repository.BankLedgerAccountRepository;
import org.bank.bms.transaction.repository.IdempotencyRecordRepository;
import org.bank.bms.transaction.repository.LedgerEntryRepository;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

@Service
public class FraudReviewService {

    private final TransactionRepository transactionRepository;
    private final AccountRepository accountRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final BankLedgerAccountRepository bankLedgerAccountRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    public FraudReviewService(
            TransactionRepository transactionRepository,
            AccountRepository accountRepository,
            LedgerEntryRepository ledgerEntryRepository,
            BankLedgerAccountRepository bankLedgerAccountRepository,
            IdempotencyRecordRepository idempotencyRecordRepository,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.transactionRepository = transactionRepository;
        this.accountRepository = accountRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.bankLedgerAccountRepository = bankLedgerAccountRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
    }

    // =========================================================
    // PENDING FRAUD REVIEW QUEUE
    // =========================================================

    @Transactional(readOnly = true)
    public Page<FraudReviewResponseDto> getPendingReviewQueue(
            Pageable pageable
    ) {
        return transactionRepository
                .findByFraudStatusAndStatus(
                        FraudStatus.HOLD,
                        TransactionStatus.PENDING,
                        pageable
                )
                .map(this::toResponseDto);
    }

    /**
     * Read-only, filterable fraud register. This method never exposes decision
     * actions; approval/rejection remain guarded by validatePendingHoldTransaction.
     */
    @Transactional(readOnly = true)
    public Page<FraudReviewResponseDto> searchFraudRegister(
            FraudStatus fraudStatus,
            TransactionStatus transactionStatus,
            TransactionType transactionType,
            Integer minScore,
            Integer maxScore,
            BigDecimal minAmount,
            BigDecimal maxAmount,
            OffsetDateTime fromDate,
            OffsetDateTime toDate,
            String search,
            Pageable pageable
    ) {
        if (minScore != null && minScore < 0) {
            throw new IllegalArgumentException("Minimum risk score cannot be negative");
        }
        if (maxScore != null && maxScore < 0) {
            throw new IllegalArgumentException("Maximum risk score cannot be negative");
        }
        if (minScore != null && maxScore != null && minScore > maxScore) {
            throw new IllegalArgumentException("Minimum risk score cannot exceed maximum risk score");
        }
        if (minAmount != null && minAmount.signum() < 0) {
            throw new IllegalArgumentException("Minimum amount cannot be negative");
        }
        if (maxAmount != null && maxAmount.signum() < 0) {
            throw new IllegalArgumentException("Maximum amount cannot be negative");
        }
        if (minAmount != null && maxAmount != null && minAmount.compareTo(maxAmount) > 0) {
            throw new IllegalArgumentException("Minimum amount cannot exceed maximum amount");
        }
        if (fromDate != null && toDate != null && fromDate.isAfter(toDate)) {
            throw new IllegalArgumentException("Start date cannot be after end date");
        }

        String normalizedSearch = (search == null || search.isBlank()) ? "" : search.trim();
        return transactionRepository.searchFraudRegister(
                fraudStatus, transactionStatus, transactionType,
                minScore, maxScore, minAmount, maxAmount,
                fromDate, toDate, normalizedSearch, pageable
        ).map(this::toResponseDto);
    }

    // =========================================================
    // ON-DEMAND FRAUD INVESTIGATION DETAILS
    // =========================================================

    @Transactional
    public FraudInvestigationDetailsDto getInvestigationDetails(
            UUID transactionId,
            String staffSubject,
            String ipAddress
    ) {
        Transaction transaction = transactionRepository
                .findForFraudInvestigation(transactionId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Transaction not found"));

        validatePendingHoldTransaction(transaction);

        String sourceAccountNumber = null;
        String sourceAccountHolderName = null;
        String sourceAccountHolderPhone = null;
        String sourceAccountHolderEmail = null;

        boolean customerFundsAreLeaving =
                transaction.getTransactionType() == TransactionType.TRANSFER
                        || transaction.getTransactionType() == TransactionType.WITHDRAWAL;

        if (customerFundsAreLeaving) {
            Account sourceAccount = transaction.getFromAccount();
            if (sourceAccount == null || sourceAccount.getCustomer() == null
                    || sourceAccount.getCustomer().getUser() == null) {
                throw new IllegalStateException(
                        "The source account holder could not be resolved for this transaction"
                );
            }

            var customer = sourceAccount.getCustomer();
            var registeredUser = customer.getUser();
            sourceAccountNumber = sourceAccount.getAccountNumber();
            sourceAccountHolderName = (customer.getFirstName() + " "
                    + customer.getLastName()).trim();
            sourceAccountHolderPhone = customer.getPhone();
            sourceAccountHolderEmail = registeredUser.getEmail();
        }

        String auditDescription = customerFundsAreLeaving
                ? "Viewed fraud investigation details and registered contact information for the source-account holder"
                : "Viewed fraud investigation details; this transaction has no outgoing customer source account";

        auditLogService.logAction(
                staffSubject,
                "FRAUD_INVESTIGATION_DETAILS_VIEWED",
                "TRANSACTION",
                transaction.getId(),
                auditDescription,
                ipAddress
        );

        return new FraudInvestigationDetailsDto(
                transaction.getId(),
                transaction.getTransactionType(),
                sourceAccountNumber,
                sourceAccountHolderName,
                sourceAccountHolderPhone,
                sourceAccountHolderEmail
        );
    }

    // =========================================================
    // APPROVE HELD TRANSACTION
    // =========================================================

    @Transactional
    public FraudReviewResponseDto approveTransaction(
            UUID transactionId,
            String staffSubject,
            String ipAddress
    ) {
        Transaction transaction = transactionRepository
                .findByIdForUpdate(transactionId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Transaction not found"));

        validatePendingHoldTransaction(transaction);

        BigDecimal amount = transaction.getAmount();

        if (amount == null || amount.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException(
                    "Transaction amount must be greater than zero"
            );
        }

        if (transaction.getTransactionType() == TransactionType.TRANSFER) {

            approveTransfer(transaction, amount);

        } else if (transaction.getTransactionType() == TransactionType.WITHDRAWAL) {

            approveWithdrawal(transaction, amount);

        } else if (transaction.getTransactionType() == TransactionType.DEPOSIT) {

            approveDeposit(transaction, amount);

        } else {
            throw new IllegalStateException(
                    "Unsupported transaction type for fraud approval"
            );
        }

        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(OffsetDateTime.now());

        // Keep HOLD as the original fraud classification.
        Transaction saved = transactionRepository.save(transaction);

        // Notify AML monitoring after this approved transaction commits.
        eventPublisher.publishEvent(
                new TransactionCompletedEvent(saved.getId())
        );

        updateIdempotencyStatus(saved.getId(), "COMPLETED");

        auditLogService.logAction(
                staffSubject,
                "FRAUD_HOLD_APPROVED",
                "TRANSACTION",
                saved.getId(),
                "Manually approved held "
                        + saved.getTransactionType().name().toLowerCase()
                        + " transaction",
                ipAddress
        );

        notifyApproval(saved);

        return toResponseDto(saved);
    }

    // =========================================================
    // APPROVE TRANSFER
    // =========================================================

    private void approveTransfer(
            Transaction transaction,
            BigDecimal amount
    ) {
        String fromAccountNumber = transaction.getFromAccount() != null
                ? transaction.getFromAccount().getAccountNumber()
                : null;

        String toAccountNumber = transaction.getToAccount() != null
                ? transaction.getToAccount().getAccountNumber()
                : null;

        if (fromAccountNumber == null || toAccountNumber == null) {
            throw new IllegalStateException(
                    "Source and destination accounts are required for transfer approval"
            );
        }

        if (fromAccountNumber.equals(toAccountNumber)) {
            throw new IllegalStateException(
                    "Source and destination accounts cannot be the same"
            );
        }

        // Lock accounts in account-number order to reduce deadlocks.
        Account firstAccount;
        Account secondAccount;

        if (fromAccountNumber.compareTo(toAccountNumber) < 0) {
            firstAccount = lockAccount(fromAccountNumber);
            secondAccount = lockAccount(toAccountNumber);
        } else {
            firstAccount = lockAccount(toAccountNumber);
            secondAccount = lockAccount(fromAccountNumber);
        }

        Account fromAccount = fromAccountNumber.equals(
                firstAccount.getAccountNumber()
        ) ? firstAccount : secondAccount;

        Account toAccount = toAccountNumber.equals(
                firstAccount.getAccountNumber()
        ) ? firstAccount : secondAccount;

        validateActiveAccount(fromAccount);
        validateActiveAccount(toAccount);

        if (!fromAccount.getCurrency().equals(toAccount.getCurrency())) {
            throw new IllegalStateException(
                    "Source and destination account currencies do not match"
            );
        }

        if (fromAccount.getBalance().compareTo(amount) < 0) {
            throw new IllegalStateException(
                    "Insufficient balance in source account to approve transaction"
            );
        }

        fromAccount.setBalance(
                fromAccount.getBalance().subtract(amount)
        );

        toAccount.setBalance(
                toAccount.getBalance().add(amount)
        );

        transaction.setFromAccount(fromAccount);
        transaction.setToAccount(toAccount);

        // Double-entry ledger: sender debit and receiver credit.
        createLedgerEntry(
                transaction,
                fromAccount,
                null,
                LedgerEntryType.DEBIT,
                amount
        );

        createLedgerEntry(
                transaction,
                toAccount,
                null,
                LedgerEntryType.CREDIT,
                amount
        );
    }

    // =========================================================
    // APPROVE WITHDRAWAL
    // =========================================================

    private void approveWithdrawal(
            Transaction transaction,
            BigDecimal amount
    ) {
        String fromAccountNumber = transaction.getFromAccount() != null
                ? transaction.getFromAccount().getAccountNumber()
                : null;

        if (fromAccountNumber == null) {
            throw new IllegalStateException(
                    "Source account is required for withdrawal approval"
            );
        }

        Account fromAccount = lockAccount(fromAccountNumber);

        validateActiveAccount(fromAccount);

        if (fromAccount.getBalance().compareTo(amount) < 0) {
            throw new IllegalStateException(
                    "Insufficient balance in source account to approve transaction"
            );
        }

        BankLedgerAccount cashAccount = getCashLedgerAccount();

        fromAccount.setBalance(
                fromAccount.getBalance().subtract(amount)
        );

        transaction.setFromAccount(fromAccount);

        // Double-entry ledger: customer debit and bank cash credit.
        createLedgerEntry(
                transaction,
                fromAccount,
                null,
                LedgerEntryType.DEBIT,
                amount
        );

        createLedgerEntry(
                transaction,
                null,
                cashAccount,
                LedgerEntryType.CREDIT,
                amount
        );
    }

    // =========================================================
    // APPROVE DEPOSIT
    // =========================================================

    private void approveDeposit(
            Transaction transaction,
            BigDecimal amount
    ) {
        String toAccountNumber = transaction.getToAccount() != null
                ? transaction.getToAccount().getAccountNumber()
                : null;

        if (toAccountNumber == null) {
            throw new IllegalStateException(
                    "Destination account is required for deposit approval"
            );
        }

        Account toAccount = lockAccount(toAccountNumber);

        validateActiveAccount(toAccount);

        BankLedgerAccount cashAccount = getCashLedgerAccount();

        // Credit the customer's account only after staff approval.
        toAccount.setBalance(
                toAccount.getBalance().add(amount)
        );

        transaction.setToAccount(toAccount);

        // Double-entry ledger:
        // Bank cash increases and customer account increases.
        createLedgerEntry(
                transaction,
                null,
                cashAccount,
                LedgerEntryType.DEBIT,
                amount
        );

        createLedgerEntry(
                transaction,
                toAccount,
                null,
                LedgerEntryType.CREDIT,
                amount
        );
    }

    // =========================================================
    // REJECT HELD TRANSACTION
    // =========================================================

    @Transactional
    public FraudReviewResponseDto rejectTransaction(
            UUID transactionId,
            String staffSubject,
            String reason,
            String ipAddress
    ) {
        Transaction transaction = transactionRepository
                .findByIdForUpdate(transactionId)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Transaction not found"));

        validatePendingHoldTransaction(transaction);

        // No account balance changes or ledger entries on rejection.
        transaction.setStatus(TransactionStatus.FAILED);

        // Preserve HOLD as the original fraud classification.
        Transaction saved = transactionRepository.save(transaction);

        updateIdempotencyStatus(saved.getId(), "FAILED");

        String rejectionReason = (reason == null || reason.isBlank())
                ? "No reason provided"
                : reason.trim();

        auditLogService.logAction(
                staffSubject,
                "FRAUD_HOLD_REJECTED",
                "TRANSACTION",
                saved.getId(),
                "Rejected held "
                        + saved.getTransactionType().name().toLowerCase()
                        + " transaction. Reason: "
                        + rejectionReason,
                ipAddress
        );

        Account customerAccount = getCustomerAccountForTransaction(saved);

        UUID customerUserId = customerAccount
                .getCustomer()
                .getUser()
                .getId();

        publishNotification(
                customerUserId,
                "Transaction Rejected",
                "Your " + saved.getTransactionType().name().toLowerCase()
                        + " of INR " + saved.getAmount()
                        + " was rejected after review. Reason: "
                        + rejectionReason
                        + ". Reference: " + saved.getId()
        );

        return toResponseDto(saved);
    }

    // =========================================================
    // NOTIFICATIONS
    // =========================================================

    private void notifyApproval(Transaction transaction) {

        Account customerAccount = getCustomerAccountForTransaction(transaction);

        UUID customerUserId = customerAccount
                .getCustomer()
                .getUser()
                .getId();

        String transactionName = transaction.getTransactionType()
                .name()
                .toLowerCase();

        publishNotification(
                customerUserId,
                "Transaction Approved",
                "Your " + transactionName
                        + " of INR " + transaction.getAmount()
                        + " has been approved and completed. Reference: "
                        + transaction.getId()
        );

        // A completed transfer also notifies the receiver.
        if (transaction.getTransactionType() == TransactionType.TRANSFER) {

            UUID receiverUserId = transaction.getToAccount()
                    .getCustomer()
                    .getUser()
                    .getId();

            publishNotification(
                    receiverUserId,
                    "Money Received",
                    "You have received INR " + transaction.getAmount()
                            + " from a completed transfer. Reference: "
                            + transaction.getId()
            );
        }
    }

    private void publishNotification(
            UUID userId,
            String title,
            String message
    ) {
        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        userId,
                        title,
                        message,
                        NotificationType.TRANSACTION
                )
        );
    }

    // =========================================================
    // COMMON HELPERS
    // =========================================================

    private Account getCustomerAccountForTransaction(
            Transaction transaction
    ) {
        if (transaction.getTransactionType() == TransactionType.DEPOSIT) {

            if (transaction.getToAccount() == null) {
                throw new IllegalStateException(
                        "Destination account is missing for deposit transaction"
                );
            }

            return transaction.getToAccount();
        }

        if (transaction.getFromAccount() == null) {
            throw new IllegalStateException(
                    "Source account is missing for transaction"
            );
        }

        return transaction.getFromAccount();
    }

    private void validatePendingHoldTransaction(
            Transaction transaction
    ) {
        if (transaction.getFraudStatus() != FraudStatus.HOLD) {
            throw new IllegalStateException(
                    "Only transactions on HOLD status can be manually reviewed"
            );
        }

        if (transaction.getStatus() != TransactionStatus.PENDING) {
            throw new IllegalStateException(
                    "Transaction is not in PENDING state"
            );
        }
    }

    private Account lockAccount(String accountNumber) {
        return accountRepository
                .findByAccountNumberForUpdate(accountNumber)
                .orElseThrow(() ->
                        new ResourceNotFoundException("Account not found"));
    }

    private void validateActiveAccount(Account account) {
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new IllegalStateException(
                    "Account " + account.getAccountNumber()
                            + " is not active"
            );
        }
    }

    private BankLedgerAccount getCashLedgerAccount() {
        return bankLedgerAccountRepository
                .findByAccountCode("CASH_IN_HAND")
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Bank cash ledger account not found"
                        ));
    }

    private void createLedgerEntry(
            Transaction transaction,
            Account account,
            BankLedgerAccount bankLedgerAccount,
            LedgerEntryType entryType,
            BigDecimal amount
    ) {
        LedgerEntry entry = new LedgerEntry();

        entry.setTransaction(transaction);
        entry.setAccount(account);
        entry.setBankLedgerAccount(bankLedgerAccount);
        entry.setEntryType(entryType);
        entry.setAmount(amount);

        ledgerEntryRepository.save(entry);
    }

    private void updateIdempotencyStatus(
            UUID transactionId,
            String status
    ) {
        idempotencyRecordRepository
                .findByTransactionId(transactionId)
                .ifPresent(record -> {
                    record.setStatus(status);
                    record.setUpdatedAt(OffsetDateTime.now());
                    idempotencyRecordRepository.save(record);
                });
    }

    private FraudReviewResponseDto toResponseDto(
            Transaction transaction
    ) {
        return new FraudReviewResponseDto(
                transaction.getId(),
                transaction.getTransactionType(),
                transaction.getFromAccount() != null
                        ? transaction.getFromAccount().getAccountNumber()
                        : null,
                transaction.getToAccount() != null
                        ? transaction.getToAccount().getAccountNumber()
                        : null,
                transaction.getAmount(),
                transaction.getFraudScore(),
                transaction.getFraudStatus(),
                transaction.getStatus(),
                transaction.getCreatedAt(),
                transaction.getFraudReasons() != null
                        ? List.copyOf(transaction.getFraudReasons())
                        : List.of()
        );
    }
}
