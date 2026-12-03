package org.bank.bms.transaction.service;

import org.bank.bms.compliance.event.TransactionCompletedEvent;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.loan.entity.*;
import org.bank.bms.loan.repository.LoanLatePaymentChargeRepository;
import org.bank.bms.loan.repository.LoanRepaymentScheduleRepository;
import org.bank.bms.transaction.dto.DepositRequestDto;
import org.bank.bms.transaction.dto.DepositResponseDto;
import org.bank.bms.transaction.dto.TransferRequestDto;
import org.bank.bms.transaction.dto.TransferResponseDto;
import org.bank.bms.transaction.dto.WithdrawalRequestDto;
import org.bank.bms.transaction.dto.WithdrawalResponseDto;
import org.bank.bms.transaction.entity.BankLedgerAccount;
import org.bank.bms.transaction.entity.IdempotencyRecord;
import org.bank.bms.transaction.entity.LedgerEntry;
import org.bank.bms.transaction.entity.LedgerEntryType;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.entity.StaffWithdrawalVerification;
import org.bank.bms.loan.repository.LoanRepaymentRepository;
import org.bank.bms.loan.repository.LoanRepository;
import org.bank.bms.loan.dto.LoanRepaymentMode;
import java.time.temporal.ChronoUnit;
import org.bank.bms.loan.dto.LoanRepaymentRequestDto;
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
import org.bank.bms.employee.entity.Employee;
import org.bank.bms.employee.repository.EmployeeRepository;
import org.bank.bms.transaction.dto.TransactionHistoryResponseDto;
import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;
import org.bank.bms.fraud.dto.FraudEvaluationResultDto;
import org.bank.bms.fraud.service.FraudDetectionService;

import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import jakarta.persistence.EntityManager;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.OffsetDateTime;

@Service
public class TransactionService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final StaffWithdrawalVerificationRepository staffWithdrawalVerificationRepository;
    private final LedgerEntryRepository ledgerEntryRepository;
    private final UserRepository userRepository;
    private final CustomerRepository customerRepository;
    private final EmployeeRepository employeeRepository;
    private final BankLedgerAccountRepository bankLedgerAccountRepository;
    private final IdempotencyRecordRepository idempotencyRecordRepository;
    private final EntityManager entityManager;
    private final LoanRepaymentRepository loanRepaymentRepository;
    private final LoanRepository loanRepository;
    private final LoanRepaymentScheduleRepository loanRepaymentScheduleRepository;
    private final LoanLatePaymentChargeRepository loanLatePaymentChargeRepository;
    private final BigDecimal lateFeePercentage;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;
    private final FraudDetectionService fraudDetectionService;
    private final TransactionPinService transactionPinService;

    @Value("${banking.loan.delinquency.zone:Asia/Kolkata}")
    private String loanDelinquencyZone = "Asia/Kolkata";

    public TransactionService(
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            StaffWithdrawalVerificationRepository staffWithdrawalVerificationRepository,
            LedgerEntryRepository ledgerEntryRepository,
            UserRepository userRepository,
            CustomerRepository customerRepository,
            EmployeeRepository employeeRepository,
            BankLedgerAccountRepository bankLedgerAccountRepository,
            IdempotencyRecordRepository idempotencyRecordRepository,
            EntityManager entityManager,
            LoanRepaymentRepository loanRepaymentRepository,
            LoanRepository loanRepository,
            LoanRepaymentScheduleRepository loanRepaymentScheduleRepository,
            LoanLatePaymentChargeRepository loanLatePaymentChargeRepository,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher,
            FraudDetectionService fraudDetectionService,
            TransactionPinService transactionPinService,
            @Value("${banking.loan.late-fee.percentage:2.00}") BigDecimal lateFeePercentage
    ) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.staffWithdrawalVerificationRepository = staffWithdrawalVerificationRepository;
        this.ledgerEntryRepository = ledgerEntryRepository;
        this.userRepository = userRepository;
        this.customerRepository = customerRepository;
        this.employeeRepository = employeeRepository;
        this.bankLedgerAccountRepository = bankLedgerAccountRepository;
        this.idempotencyRecordRepository = idempotencyRecordRepository;
        this.entityManager = entityManager;
        this.loanRepaymentRepository = loanRepaymentRepository;
        this.loanRepository = loanRepository;
        this.loanRepaymentScheduleRepository = loanRepaymentScheduleRepository;
        this.loanLatePaymentChargeRepository = loanLatePaymentChargeRepository;
        if (lateFeePercentage == null
                || lateFeePercentage.compareTo(BigDecimal.ZERO) <= 0
                || lateFeePercentage.compareTo(new BigDecimal("100")) > 0) {
            throw new IllegalArgumentException(
                    "Late fee percentage must be greater than 0 and no more than 100"
            );
        }
        this.lateFeePercentage = lateFeePercentage;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
        this.fraudDetectionService = fraudDetectionService;
        this.transactionPinService = transactionPinService;
    }

    // =========================================================
    // TRANSFER
    // =========================================================

    @Transactional
    public TransferResponseDto transferMoney(
            TransferRequestDto request,
            String keycloakSubject,
            String idempotencyKey,
            String ipAddress
    ) {

        // 1. Validate idempotency key
        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > 100) {

            throw new IllegalStateException(
                    "A valid Idempotency-Key is required"
            );
        }

        // 2. Validate source and destination accounts
        if (request.fromAccountNumber()
                .equals(request.toAccountNumber())) {

            throw new IllegalStateException(
                    "Source and destination accounts must be different"
            );
        }

        // 3. Validate transfer amount
        if (request.amount() == null
                || request.amount().compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalStateException(
                    "Transfer amount must be greater than zero"
            );
        }

        // 4. Find logged-in user
        User user = userRepository
                .findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        // 5. Find customer linked to user
        Customer customer = customerRepository
                .findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        // 6. Generate request hash
        String requestHash = generateRequestHash(
                request.fromAccountNumber()
                        + "|"
                        + request.toAccountNumber(),
                request.amount()
        );

        // 7. Register idempotency key
        int inserted = idempotencyRecordRepository.insertIfAbsent(
                user.getId(),
                idempotencyKey,
                "TRANSFER",
                requestHash
        );

        // 8. Handle duplicate request
        if (inserted == 0) {

            IdempotencyRecord existingRecord =
                    idempotencyRecordRepository
                            .findByUserIdAndOperationTypeAndIdempotencyKey(
                                    user.getId(),
                                    "TRANSFER",
                                    idempotencyKey
                            )
                            .orElseThrow(() -> new IllegalStateException(
                                    "Could not retrieve idempotency record"
                            ));

            // Reject key reuse with different request data
            if (!existingRecord.getRequestHash()
                    .equals(requestHash)) {

                throw new IllegalStateException(
                        "Idempotency key was already used for a different request"
                );
            }

            // Allow replaying transactions that have reached a final or review state.
            if (existingRecord.getTransactionId() == null
                    || !List.of("COMPLETED", "FAILED", "PENDING_APPROVAL")
                    .contains(existingRecord.getStatus())) {

                throw new IllegalStateException(
                        "Request is still being processed"
                );
            }

            // Retrieve original transaction
            Transaction originalTransaction =
                    transactionRepository
                            .findById(existingRecord.getTransactionId())
                            .orElseThrow(() ->
                                    new ResourceNotFoundException(
                                            "Original transaction not found"
                                    ));

            // Return original transfer response
            return new TransferResponseDto(
                    originalTransaction.getId(),
                    originalTransaction.getFromAccount()
                            .getAccountNumber(),
                    originalTransaction.getToAccount()
                            .getAccountNumber(),
                    originalTransaction.getAmount(),
                    originalTransaction.getStatus(),
                    originalTransaction.getCreatedAt()
            );
        }

        // 9. Lock both accounts in account-number order
        String firstAccountNumber;
        String secondAccountNumber;

        if (request.fromAccountNumber()
                .compareTo(request.toAccountNumber()) < 0) {

            firstAccountNumber = request.fromAccountNumber();
            secondAccountNumber = request.toAccountNumber();

        } else {

            firstAccountNumber = request.toAccountNumber();
            secondAccountNumber = request.fromAccountNumber();
        }

        Account firstAccount = accountRepository
                .findByAccountNumberForUpdate(firstAccountNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"
                ));

        Account secondAccount = accountRepository
                .findByAccountNumberForUpdate(secondAccountNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"
                ));

        // 10. Identify sender and receiver
        Account fromAccount;
        Account toAccount;

        if (firstAccount.getAccountNumber()
                .equals(request.fromAccountNumber())) {

            fromAccount = firstAccount;
            toAccount = secondAccount;

        } else {

            fromAccount = secondAccount;
            toAccount = firstAccount;
        }

        // 11. Verify source account ownership
        if (!fromAccount.getCustomer()
                .getId()
                .equals(customer.getId())) {

            throw new AccessDeniedException(
                    "You are not authorized to transfer from this account"
            );
        }

        // Validate Transaction PIN
        transactionPinService.validatePin(customer.getId(), request.transactionPin());
        transactionPinService.lockPinStateForTransaction(customer.getId());

        // 12. Verify account statuses
        if (fromAccount.getStatus() != AccountStatus.ACTIVE) {

            throw new IllegalStateException(
                    "Source account is not active"
            );
        }

        if (toAccount.getStatus() != AccountStatus.ACTIVE) {

            throw new IllegalStateException(
                    "Destination account is not active"
            );
        }

        // 13. Verify currency
        if (!fromAccount.getCurrency()
                .equals(toAccount.getCurrency())) {

            throw new IllegalStateException(
                    "Accounts must have the same currency"
            );
        }

        // 14. Check sender balance
        if (fromAccount.getBalance()
                .compareTo(request.amount()) < 0) {

            throw new IllegalStateException(
                    "Insufficient account balance"
            );
        }

        // ------------------------------------------------------------------
        // FRAUD CHECK GATEWAY
        // ------------------------------------------------------------------
        FraudEvaluationResultDto fraudResult = fraudDetectionService.evaluateTransaction(
                fromAccount.getId(),
                request.amount()
        );

        if (fraudResult.isBlocked()) {

            Transaction blockedTransaction = new Transaction();

            blockedTransaction.setTransactionType(TransactionType.TRANSFER);
            blockedTransaction.setFromAccount(fromAccount);
            blockedTransaction.setToAccount(toAccount);
            blockedTransaction.setAmount(request.amount());
            blockedTransaction.setStatus(TransactionStatus.FAILED);
            blockedTransaction.setFraudScore(fraudResult.riskScore());
            blockedTransaction.setFraudStatus(FraudStatus.BLOCK);
            blockedTransaction.setFraudReasons(fraudResult.reasons());

            Transaction savedBlockedTransaction =
                    transactionRepository.saveAndFlush(blockedTransaction);

            // Update idempotency record.
            IdempotencyRecord idempotencyRecord = idempotencyRecordRepository
                    .findByUserIdAndOperationTypeAndIdempotencyKey(
                            user.getId(),
                            "TRANSFER",
                            idempotencyKey
                    )
                    .orElseThrow(() ->
                            new IllegalStateException("Idempotency record not found"));

            idempotencyRecord.setTransactionId(savedBlockedTransaction.getId());
            idempotencyRecord.setStatus("FAILED");
            idempotencyRecord.setUpdatedAt(OffsetDateTime.now());
            idempotencyRecordRepository.save(idempotencyRecord);

            // Record blocked attempt in audit logs.
            auditLogService.logAction(
                    keycloakSubject,
                    "TRANSFER_BLOCKED_BY_FRAUD",
                    "TRANSACTION",
                    savedBlockedTransaction.getId(),
                    "Transfer blocked by fraud detection. Reasons: "
                            + String.join(", ", fraudResult.reasons()),
                    ipAddress
            );

            publishFraudNotification(
                    fromAccount.getCustomer().getUser().getId(),
                    "Transfer Blocked",
                    "Your transfer of INR " + request.amount()
                            + " was blocked by our security system. "
                            + "No money was deducted. Reference: "
                            + savedBlockedTransaction.getId()
            );

            return new TransferResponseDto(
                    savedBlockedTransaction.getId(),
                    fromAccount.getAccountNumber(),
                    toAccount.getAccountNumber(),
                    savedBlockedTransaction.getAmount(),
                    savedBlockedTransaction.getStatus(),
                    savedBlockedTransaction.getCreatedAt()
            );
        }

        // Handle HOLD status: Save transaction as PENDING without deducting balance or creating ledger entries
        if (fraudResult.status() == FraudStatus.HOLD) {
            Transaction pendingTransaction = new Transaction();
            pendingTransaction.setTransactionType(TransactionType.TRANSFER);
            pendingTransaction.setFromAccount(fromAccount);
            pendingTransaction.setToAccount(toAccount);
            pendingTransaction.setAmount(request.amount());
            pendingTransaction.setStatus(TransactionStatus.PENDING);
            pendingTransaction.setFraudScore(fraudResult.riskScore());
            pendingTransaction.setFraudStatus(FraudStatus.HOLD);
            pendingTransaction.setFraudReasons(fraudResult.reasons());

            Transaction savedPendingTx = transactionRepository.saveAndFlush(pendingTransaction);

            // Update idempotency record
            IdempotencyRecord idempotencyRecord = idempotencyRecordRepository
                    .findByUserIdAndOperationTypeAndIdempotencyKey(user.getId(), "TRANSFER", idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Idempotency record not found"));

            idempotencyRecord.setTransactionId(savedPendingTx.getId());
            idempotencyRecord.setStatus("PENDING_APPROVAL");
            idempotencyRecord.setUpdatedAt(OffsetDateTime.now());
            idempotencyRecordRepository.save(idempotencyRecord);

            // Audit log for fraud hold
            auditLogService.logAction(
                    keycloakSubject,
                    "TRANSFER_HELD_FOR_REVIEW",
                    "TRANSACTION",
                    savedPendingTx.getId(),
                    "Transfer placed on HOLD for staff review. Reasons: " + String.join(", ", fraudResult.reasons()),
                    ipAddress
            );

            publishFraudNotification(
                    fromAccount.getCustomer().getUser().getId(),
                    "Transfer Under Review",
                    "Your transfer of INR " + request.amount()
                            + " is awaiting additional security review. "
                            + "No money has been deducted. Reference: "
                            + savedPendingTx.getId()
            );

            return new TransferResponseDto(
                    savedPendingTx.getId(),
                    fromAccount.getAccountNumber(),
                    toAccount.getAccountNumber(),
                    savedPendingTx.getAmount(),
                    savedPendingTx.getStatus(),
                    savedPendingTx.getCreatedAt()
            );
        }
        // ------------------------------------------------------------------

        // 15. Deduct money from sender
        fromAccount.setBalance(
                fromAccount.getBalance()
                        .subtract(request.amount())
        );

        // 16. Add money to receiver
        toAccount.setBalance(
                toAccount.getBalance()
                        .add(request.amount())
        );

        // 17. Create transaction record
        Transaction transaction = new Transaction();

        transaction.setTransactionType(TransactionType.TRANSFER);
        transaction.setFromAccount(fromAccount);
        transaction.setToAccount(toAccount);
        transaction.setAmount(request.amount());
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(OffsetDateTime.now());

        // Store evaluated risk score and status
        transaction.setFraudScore(fraudResult.riskScore());
        transaction.setFraudStatus(fraudResult.status());
        transaction.setFraudReasons(fraudResult.reasons());

        Transaction savedTransaction =
                transactionRepository.saveAndFlush(transaction);

        // Refresh transaction to retrieve generated values
        entityManager.refresh(savedTransaction);

        // Notify AML monitoring after this transaction commits.
        eventPublisher.publishEvent(
                new TransactionCompletedEvent(savedTransaction.getId())
        );

        // 18. Create DEBIT ledger entry
        LedgerEntry debitEntry = new LedgerEntry();

        debitEntry.setTransaction(savedTransaction);
        debitEntry.setAccount(fromAccount);
        debitEntry.setEntryType(LedgerEntryType.DEBIT);
        debitEntry.setAmount(request.amount());

        ledgerEntryRepository.save(debitEntry);

        // 19. Create CREDIT ledger entry
        LedgerEntry creditEntry = new LedgerEntry();

        creditEntry.setTransaction(savedTransaction);
        creditEntry.setAccount(toAccount);
        creditEntry.setEntryType(LedgerEntryType.CREDIT);
        creditEntry.setAmount(request.amount());

        ledgerEntryRepository.save(creditEntry);

        // 20. Update idempotency record
        IdempotencyRecord idempotencyRecord =
                idempotencyRecordRepository
                        .findByUserIdAndOperationTypeAndIdempotencyKey(
                                user.getId(),
                                "TRANSFER",
                                idempotencyKey
                        )
                        .orElseThrow(() -> new IllegalStateException(
                                "Idempotency record not found"
                        ));

        idempotencyRecord.setTransactionId(
                savedTransaction.getId()
        );

        idempotencyRecord.setStatus("COMPLETED");

        idempotencyRecord.setUpdatedAt(
                OffsetDateTime.now()
        );

        idempotencyRecordRepository.save(
                idempotencyRecord
        );

        // 21. Record transfer in audit logs
        String description = "Transfer of "
                + request.amount()
                + " INR from account "
                + fromAccount.getAccountNumber()
                + " to account "
                + toAccount.getAccountNumber();

        auditLogService.logAction(
                keycloakSubject,
                "TRANSFER_COMPLETED",
                "TRANSACTION",
                savedTransaction.getId(),
                description,
                ipAddress
        );

        // Notify the sender
        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        fromAccount.getCustomer().getUser().getId(),
                        "Transfer Successful",
                        "Your transfer of INR " + request.amount()
                                + " to account ending "
                                + toAccount.getAccountNumber()
                                .substring(toAccount.getAccountNumber().length() - 4)
                                + " was successful.",
                        NotificationType.TRANSACTION
                )
        );

        // Notify the receiver
        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        toAccount.getCustomer().getUser().getId(),
                        "Money Received",
                        "You have received INR " + request.amount()
                                + " from an account ending "
                                + fromAccount.getAccountNumber()
                                .substring(fromAccount.getAccountNumber().length() - 4)
                                + ".",
                        NotificationType.TRANSACTION
                )
        );

        // 22. Return transfer response
        return new TransferResponseDto(
                savedTransaction.getId(),
                fromAccount.getAccountNumber(),
                toAccount.getAccountNumber(),
                savedTransaction.getAmount(),
                savedTransaction.getStatus(),
                savedTransaction.getCreatedAt()
        );
    }

    // =========================================================
    // DEPOSIT WITH IDEMPOTENCY
    // =========================================================

    @Transactional
    public DepositResponseDto depositMoney(
            DepositRequestDto request,
            String keycloakSubject,
            String idempotencyKey,
            String ipAddress
    ) {

        // 1. Validate deposit amount
        if (request.amount() == null
                || request.amount().compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalStateException(
                    "Deposit amount must be greater than zero"
            );
        }

        // 2. Validate idempotency key
        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > 100) {

            throw new IllegalStateException(
                    "A valid Idempotency-Key is required"
            );
        }

        // 3. Find logged-in user
        User user = userRepository
                .findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        // 4. Determine whether the logged-in user is a customer or bank staff
        boolean isBankStaff = "BANK_STAFF".equals(user.getRole());

        Customer customer = null;
        Employee employee = null;

        if (isBankStaff) {

            // Find employee profile linked to bank staff user
            employee = employeeRepository
                    .findByUserId(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Employee profile not found"
                    ));

            // Only active bank staff can process deposits
            if (!"ACTIVE".equals(employee.getStatus())) {
                throw new AccessDeniedException(
                        "Inactive bank staff cannot process deposits"
                );
            }

        } else if ("CUSTOMER".equals(user.getRole())) {

            // Find customer profile linked to customer user
            customer = customerRepository
                    .findByUser_Id(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Customer profile not found"
                    ));

        } else {

            throw new AccessDeniedException(
                    "You are not authorized to process deposits"
            );
        }

        // 5. Generate hash of request details
        String requestHash = generateRequestHash(
                request.accountNumber(),
                request.amount()
        );

        // 6. Register idempotency key
        int inserted = idempotencyRecordRepository.insertIfAbsent(
                user.getId(),
                idempotencyKey,
                "DEPOSIT",
                requestHash
        );

        // 7. Handle duplicate request
        if (inserted == 0) {

            IdempotencyRecord existingRecord =
                    idempotencyRecordRepository
                            .findByUserIdAndOperationTypeAndIdempotencyKey(
                                    user.getId(),
                                    "DEPOSIT",
                                    idempotencyKey
                            )
                            .orElseThrow(() -> new IllegalStateException(
                                    "Could not retrieve idempotency record"
                            ));

            // Same key cannot be reused for a different request
            if (!existingRecord.getRequestHash()
                    .equals(requestHash)) {

                throw new IllegalStateException(
                        "Idempotency key was already used for a different request"
                );
            }

            // Allow replaying completed, failed, and held deposits.
            if (existingRecord.getTransactionId() == null
                    || !List.of("COMPLETED", "FAILED", "PENDING_APPROVAL")
                    .contains(existingRecord.getStatus())) {

                throw new IllegalStateException(
                        "Request is still being processed"
                );
            }

            // Retrieve original transaction
            Transaction originalTransaction =
                    transactionRepository
                            .findById(existingRecord.getTransactionId())
                            .orElseThrow(() ->
                                    new ResourceNotFoundException(
                                            "Original transaction not found"
                                    ));

            // Return original deposit response
            return new DepositResponseDto(
                    originalTransaction.getId(),
                    originalTransaction.getToAccount()
                            .getAccountNumber(),
                    originalTransaction.getAmount(),
                    originalTransaction.getStatus(),
                    originalTransaction.getCreatedAt()
            );
        }

        // 8. Find and lock customer account
        Account account = accountRepository
                .findByAccountNumberForUpdate(request.accountNumber())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"
                ));

        // 9. Customers can deposit only into their own accounts.
        // Bank staff can deposit into any customer's account.
        if (!isBankStaff
                && !account.getCustomer()
                .getId()
                .equals(customer.getId())) {

            throw new AccessDeniedException(
                    "You are not authorized to deposit into this account"
            );
        }

        // 10. Check account status
        if (account.getStatus() != AccountStatus.ACTIVE) {

            throw new IllegalStateException(
                    "Account is not active"
            );
        }


// ---------------------------------------------------------
// FRAUD CHECK GATEWAY FOR DEPOSITS
// ---------------------------------------------------------

        FraudEvaluationResultDto fraudResult =
                fraudDetectionService.evaluateTransaction(
                        account.getId(),
                        request.amount()
                );

// BLOCK: Save the attempt, but do not credit the account.
        if (fraudResult.isBlocked()) {

            Transaction blockedTransaction = new Transaction();

            blockedTransaction.setTransactionType(TransactionType.DEPOSIT);
            blockedTransaction.setToAccount(account);

            if (isBankStaff) {
                blockedTransaction.setEmployee(employee);
            }

            blockedTransaction.setAmount(request.amount());
            blockedTransaction.setStatus(TransactionStatus.FAILED);
            blockedTransaction.setFraudScore(fraudResult.riskScore());
            blockedTransaction.setFraudStatus(FraudStatus.BLOCK);
            blockedTransaction.setFraudReasons(fraudResult.reasons());

            Transaction savedBlockedTransaction =
                    transactionRepository.saveAndFlush(blockedTransaction);

            IdempotencyRecord idempotencyRecord =
                    idempotencyRecordRepository
                            .findByUserIdAndOperationTypeAndIdempotencyKey(
                                    user.getId(),
                                    "DEPOSIT",
                                    idempotencyKey
                            )
                            .orElseThrow(() ->
                                    new IllegalStateException("Idempotency record not found"));

            idempotencyRecord.setTransactionId(savedBlockedTransaction.getId());
            idempotencyRecord.setStatus("FAILED");
            idempotencyRecord.setUpdatedAt(OffsetDateTime.now());

            idempotencyRecordRepository.save(idempotencyRecord);

            auditLogService.logAction(
                    keycloakSubject,
                    "DEPOSIT_BLOCKED_BY_FRAUD",
                    "TRANSACTION",
                    savedBlockedTransaction.getId(),
                    "Deposit blocked by fraud detection. Reasons: "
                            + String.join(", ", fraudResult.reasons()),
                    ipAddress
            );

            publishFraudNotification(
                    account.getCustomer().getUser().getId(),
                    "Deposit Blocked",
                    "Your deposit of INR " + request.amount()
                            + " was blocked by our security system. "
                            + "The amount has not been credited. Reference: "
                            + savedBlockedTransaction.getId()
            );

            return new DepositResponseDto(
                    savedBlockedTransaction.getId(),
                    account.getAccountNumber(),
                    savedBlockedTransaction.getAmount(),
                    savedBlockedTransaction.getStatus(),
                    savedBlockedTransaction.getCreatedAt()
            );
        }

// HOLD: Save the deposit as PENDING for staff approval.
        if (fraudResult.status() == FraudStatus.HOLD) {

            Transaction pendingTransaction = new Transaction();

            pendingTransaction.setTransactionType(TransactionType.DEPOSIT);
            pendingTransaction.setToAccount(account);

            if (isBankStaff) {
                pendingTransaction.setEmployee(employee);
            }

            pendingTransaction.setAmount(request.amount());
            pendingTransaction.setStatus(TransactionStatus.PENDING);
            pendingTransaction.setFraudScore(fraudResult.riskScore());
            pendingTransaction.setFraudStatus(FraudStatus.HOLD);
            pendingTransaction.setFraudReasons(fraudResult.reasons());

            Transaction savedPendingTransaction =
                    transactionRepository.saveAndFlush(pendingTransaction);

            IdempotencyRecord idempotencyRecord =
                    idempotencyRecordRepository
                            .findByUserIdAndOperationTypeAndIdempotencyKey(
                                    user.getId(),
                                    "DEPOSIT",
                                    idempotencyKey
                            )
                            .orElseThrow(() ->
                                    new IllegalStateException("Idempotency record not found"));

            idempotencyRecord.setTransactionId(savedPendingTransaction.getId());
            idempotencyRecord.setStatus("PENDING_APPROVAL");
            idempotencyRecord.setUpdatedAt(OffsetDateTime.now());

            idempotencyRecordRepository.save(idempotencyRecord);

            auditLogService.logAction(
                    keycloakSubject,
                    "DEPOSIT_HELD_FOR_FRAUD_REVIEW",
                    "TRANSACTION",
                    savedPendingTransaction.getId(),
                    "Deposit placed on hold. Reasons: "
                            + String.join(", ", fraudResult.reasons()),
                    ipAddress
            );

            publishFraudNotification(
                    account.getCustomer().getUser().getId(),
                    "Deposit Under Review",
                    "Your deposit of INR " + request.amount()
                            + " is awaiting additional security review. "
                            + "The amount has not yet been credited. Reference: "
                            + savedPendingTransaction.getId()
            );

            return new DepositResponseDto(
                    savedPendingTransaction.getId(),
                    account.getAccountNumber(),
                    savedPendingTransaction.getAmount(),
                    savedPendingTransaction.getStatus(),
                    savedPendingTransaction.getCreatedAt()
            );
        }


        // 11. Find bank's cash ledger account
        BankLedgerAccount cashAccount = bankLedgerAccountRepository
                .findByAccountCode("CASH_IN_HAND")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bank cash ledger account not found"
                ));

        // 12. Increase customer account balance
        account.setBalance(
                account.getBalance()
                        .add(request.amount())
        );

        // 13. Create transaction record
        Transaction transaction = new Transaction();

        transaction.setTransactionType(TransactionType.DEPOSIT);
        transaction.setToAccount(account);
        transaction.setAmount(request.amount());
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(OffsetDateTime.now());

// Store the fraud evaluation result.
        transaction.setFraudScore(fraudResult.riskScore());
        transaction.setFraudStatus(fraudResult.status());
        transaction.setFraudReasons(fraudResult.reasons());

        // Record the employee for branch deposits.
        // Customer/ATM deposits will have no employee.
        if (isBankStaff) {
            transaction.setEmployee(employee);
        }

        Transaction savedTransaction =
                transactionRepository.saveAndFlush(transaction);

        // Refresh transaction to retrieve generated values
        entityManager.refresh(savedTransaction);

        // Notify AML monitoring after this transaction commits.
        eventPublisher.publishEvent(
                new TransactionCompletedEvent(savedTransaction.getId())
        );

        // 14. Debit bank cash ledger account
        LedgerEntry debitEntry = new LedgerEntry();

        debitEntry.setTransaction(savedTransaction);
        debitEntry.setBankLedgerAccount(cashAccount);
        debitEntry.setEntryType(LedgerEntryType.DEBIT);
        debitEntry.setAmount(request.amount());

        ledgerEntryRepository.save(debitEntry);

        // 15. Credit customer account
        LedgerEntry creditEntry = new LedgerEntry();

        creditEntry.setTransaction(savedTransaction);
        creditEntry.setAccount(account);
        creditEntry.setEntryType(LedgerEntryType.CREDIT);
        creditEntry.setAmount(request.amount());

        ledgerEntryRepository.save(creditEntry);

        // 16. Create deposit response
        DepositResponseDto response = new DepositResponseDto(
                savedTransaction.getId(),
                account.getAccountNumber(),
                savedTransaction.getAmount(),
                savedTransaction.getStatus(),
                savedTransaction.getCreatedAt()
        );

        // 17. Update idempotency record
        IdempotencyRecord idempotencyRecord =
                idempotencyRecordRepository
                        .findByUserIdAndOperationTypeAndIdempotencyKey(
                                user.getId(),
                                "DEPOSIT",
                                idempotencyKey
                        )
                        .orElseThrow(() -> new IllegalStateException(
                                "Idempotency record not found"
                        ));

        idempotencyRecord.setTransactionId(
                savedTransaction.getId()
        );

        idempotencyRecord.setStatus("COMPLETED");

        idempotencyRecord.setUpdatedAt(
                OffsetDateTime.now()
        );

        idempotencyRecordRepository.save(
                idempotencyRecord
        );

        // 18. Record deposit in audit logs
        String description = "Deposit of "
                + request.amount()
                + " INR into account "
                + account.getAccountNumber();

        auditLogService.logAction(
                keycloakSubject,
                "DEPOSIT_COMPLETED",
                "TRANSACTION",
                savedTransaction.getId(),
                description,
                ipAddress
        );

        // 19. Notify the customer about the successful deposit
        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        account.getCustomer().getUser().getId(),
                        "Deposit Successful",
                        "Your account ending "
                                + account.getAccountNumber()
                                .substring(account.getAccountNumber().length() - 4)
                                + " has been credited with INR "
                                + request.amount()
                                + ".",
                        NotificationType.TRANSACTION
                )
        );

        // 20. Return response
        return response;
    }

    // =========================================================
    // WITHDRAWAL WITH IDEMPOTENCY
    // =========================================================

    @Transactional
    public WithdrawalResponseDto withdrawMoney(
            WithdrawalRequestDto request,
            String keycloakSubject,
            String idempotencyKey,
            String ipAddress
    ) {

        // 1. Validate withdrawal amount
        if (request.amount() == null
                || request.amount().compareTo(BigDecimal.ZERO) <= 0) {

            throw new IllegalStateException(
                    "Withdrawal amount must be greater than zero"
            );
        }

        // 2. Validate idempotency key
        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > 100) {

            throw new IllegalStateException(
                    "A valid Idempotency-Key is required"
            );
        }

        // 3. Find logged-in user
        User user = userRepository
                .findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        // 4. Determine whether the logged-in user is a customer or bank staff
        boolean isBankStaff = "BANK_STAFF".equals(user.getRole());

        Customer customer = null;
        Employee employee = null;

        if (isBankStaff) {

            // Find employee profile linked to bank staff user
            employee = employeeRepository
                    .findByUserId(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Employee profile not found"
                    ));

            // Only active bank staff can process withdrawals
            if (!"ACTIVE".equals(employee.getStatus())) {
                throw new AccessDeniedException(
                        "Inactive bank staff cannot process withdrawals"
                );
            }

        } else if ("CUSTOMER".equals(user.getRole())) {

            // Find customer profile linked to customer user
            customer = customerRepository
                    .findByUser_Id(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Customer profile not found"
                    ));

        } else {

            throw new AccessDeniedException(
                    "You are not authorized to process withdrawals"
            );
        }

        // Teller withdrawals require an explicit staff identity-verification attestation.
        // Customer withdrawals continue to use the customer's own six-digit Transaction PIN.
        if (isBankStaff) {
            if (!Boolean.TRUE.equals(request.customerIdentityVerified())) {
                throw new IllegalArgumentException(
                        "Confirm that the customer's identity has been verified before processing a teller withdrawal"
                );
            }
            if (request.verificationMethod() == null) {
                throw new IllegalArgumentException(
                        "A customer identity-verification method is required for teller withdrawals"
                );
            }
            if (request.verificationNotes() == null
                    || request.verificationNotes().trim().length() < 10) {
                throw new IllegalArgumentException(
                        "Verification notes must contain at least 10 characters"
                );
            }
            if (request.verificationReference() != null
                    && request.verificationReference().length() > 100) {
                throw new IllegalArgumentException(
                        "Verification reference cannot exceed 100 characters"
                );
            }
        } else if (request.customerIdentityVerified() != null
                || request.verificationMethod() != null
                || request.verificationReference() != null
                || request.verificationNotes() != null) {
            throw new AccessDeniedException(
                    "Customer withdrawals cannot submit staff identity-verification fields"
            );
        }

        // 5. Generate request hash
        String requestHash = isBankStaff
                ? generateRequestHash(
                request.accountNumber()
                        + "|" + request.verificationMethod().name()
                        + "|" + request.customerIdentityVerified()
                        + "|" + (request.verificationReference() == null
                        ? "" : request.verificationReference().trim())
                        + "|" + request.verificationNotes().trim(),
                request.amount()
        )
                : generateRequestHash(request.accountNumber(), request.amount());

        // 6. Register idempotency key
        int inserted = idempotencyRecordRepository.insertIfAbsent(
                user.getId(),
                idempotencyKey,
                "WITHDRAWAL",
                requestHash
        );

        // 7. Handle duplicate request
        if (inserted == 0) {

            IdempotencyRecord existingRecord =
                    idempotencyRecordRepository
                            .findByUserIdAndOperationTypeAndIdempotencyKey(
                                    user.getId(),
                                    "WITHDRAWAL",
                                    idempotencyKey
                            )
                            .orElseThrow(() -> new IllegalStateException(
                                    "Could not retrieve idempotency record"
                            ));

            // Reject reuse of key with different request
            if (!existingRecord.getRequestHash()
                    .equals(requestHash)) {

                throw new IllegalStateException(
                        "Idempotency key was already used for a different request"
                );
            }

            // Allow replaying transactions that have reached a final or review state.
            if (existingRecord.getTransactionId() == null
                    || !List.of("COMPLETED", "FAILED", "PENDING_APPROVAL")
                    .contains(existingRecord.getStatus())) {

                throw new IllegalStateException(
                        "Request is still being processed"
                );
            }

            // Retrieve original transaction
            Transaction originalTransaction =
                    transactionRepository
                            .findById(existingRecord.getTransactionId())
                            .orElseThrow(() ->
                                    new ResourceNotFoundException(
                                            "Original transaction not found"
                                    ));

            // Return original withdrawal response
            return new WithdrawalResponseDto(
                    originalTransaction.getId(),
                    originalTransaction.getFromAccount()
                            .getAccountNumber(),
                    originalTransaction.getAmount(),
                    originalTransaction.getStatus(),
                    originalTransaction.getCreatedAt()
            );
        }

        // 8. Find and lock account
        Account account = accountRepository
                .findByAccountNumberForUpdate(request.accountNumber())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"
                ));

        // 9. Customers can withdraw only from their own accounts.
        // Bank staff can process withdrawals from any customer's account.
        if (!isBankStaff) {

            if (!account.getCustomer()
                    .getId()
                    .equals(customer.getId())) {

                throw new AccessDeniedException(
                        "You are not authorized to withdraw from this account"
                );
            }

            // Customer withdrawals require a six-digit PIN. Bank Staff withdrawals do not.
            if (request.transactionPin() == null || !request.transactionPin().matches("^[0-9]{6}$")) {
                throw new IllegalArgumentException("Transaction PIN must contain exactly 6 digits");
            }
            transactionPinService.validatePin(customer.getId(), request.transactionPin());
            transactionPinService.lockPinStateForTransaction(customer.getId());
        }

        // 10. Verify account status
        if (account.getStatus() != AccountStatus.ACTIVE) {

            throw new IllegalStateException(
                    "Account is not active"
            );
        }

        // 11. Verify sufficient balance
        if (account.getBalance()
                .compareTo(request.amount()) < 0) {

            throw new IllegalStateException(
                    "Insufficient account balance"
            );
        }

        // ------------------------------------------------------------------
        // FRAUD CHECK GATEWAY FOR WITHDRAWALS
        // ------------------------------------------------------------------
        FraudEvaluationResultDto fraudResult = fraudDetectionService.evaluateTransaction(
                account.getId(),
                request.amount()
        );

        if (fraudResult.isBlocked()) {

            Transaction blockedTransaction = new Transaction();

            blockedTransaction.setTransactionType(TransactionType.WITHDRAWAL);
            blockedTransaction.setFromAccount(account);

            if (isBankStaff) {
                blockedTransaction.setEmployee(employee);
            }

            blockedTransaction.setAmount(request.amount());
            blockedTransaction.setStatus(TransactionStatus.FAILED);
            blockedTransaction.setFraudScore(fraudResult.riskScore());
            blockedTransaction.setFraudStatus(FraudStatus.BLOCK);
            blockedTransaction.setFraudReasons(fraudResult.reasons());

            Transaction savedBlockedTransaction =
                    transactionRepository.saveAndFlush(blockedTransaction);
            recordStaffWithdrawalVerification(
                    savedBlockedTransaction, employee, request, keycloakSubject, ipAddress, isBankStaff
            );

            // Update idempotency record.
            IdempotencyRecord idempotencyRecord = idempotencyRecordRepository
                    .findByUserIdAndOperationTypeAndIdempotencyKey(
                            user.getId(),
                            "WITHDRAWAL",
                            idempotencyKey
                    )
                    .orElseThrow(() ->
                            new IllegalStateException("Idempotency record not found"));

            idempotencyRecord.setTransactionId(savedBlockedTransaction.getId());
            idempotencyRecord.setStatus("FAILED");
            idempotencyRecord.setUpdatedAt(OffsetDateTime.now());
            idempotencyRecordRepository.save(idempotencyRecord);

            // Record blocked attempt in audit logs.
            auditLogService.logAction(
                    keycloakSubject,
                    "WITHDRAWAL_BLOCKED_BY_FRAUD",
                    "TRANSACTION",
                    savedBlockedTransaction.getId(),
                    "Withdrawal blocked by fraud detection. Reasons: "
                            + String.join(", ", fraudResult.reasons()),
                    ipAddress
            );

            publishFraudNotification(
                    account.getCustomer().getUser().getId(),
                    "Withdrawal Blocked",
                    "Your withdrawal of INR " + request.amount()
                            + " was blocked by our security system. "
                            + "No money was deducted. Reference: "
                            + savedBlockedTransaction.getId()
            );

            return new WithdrawalResponseDto(
                    savedBlockedTransaction.getId(),
                    account.getAccountNumber(),
                    savedBlockedTransaction.getAmount(),
                    savedBlockedTransaction.getStatus(),
                    savedBlockedTransaction.getCreatedAt()
            );
        }

        // Handle HOLD status: Save withdrawal as PENDING without deducting balance or creating ledger entries
        if (fraudResult.status() == FraudStatus.HOLD) {
            Transaction pendingTransaction = new Transaction();
            pendingTransaction.setTransactionType(TransactionType.WITHDRAWAL);
            pendingTransaction.setFromAccount(account);
            if (isBankStaff) {
                pendingTransaction.setEmployee(employee);
            }
            pendingTransaction.setAmount(request.amount());
            pendingTransaction.setStatus(TransactionStatus.PENDING);
            pendingTransaction.setFraudScore(fraudResult.riskScore());
            pendingTransaction.setFraudStatus(FraudStatus.HOLD);
            pendingTransaction.setFraudReasons(fraudResult.reasons());

            Transaction savedPendingTx = transactionRepository.saveAndFlush(pendingTransaction);
            recordStaffWithdrawalVerification(
                    savedPendingTx, employee, request, keycloakSubject, ipAddress, isBankStaff
            );

            // Update idempotency record
            IdempotencyRecord idempotencyRecord = idempotencyRecordRepository
                    .findByUserIdAndOperationTypeAndIdempotencyKey(user.getId(), "WITHDRAWAL", idempotencyKey)
                    .orElseThrow(() -> new IllegalStateException("Idempotency record not found"));

            idempotencyRecord.setTransactionId(savedPendingTx.getId());
            idempotencyRecord.setStatus("PENDING_APPROVAL");
            idempotencyRecord.setUpdatedAt(OffsetDateTime.now());
            idempotencyRecordRepository.save(idempotencyRecord);

            // Audit log for withdrawal fraud hold
            auditLogService.logAction(
                    keycloakSubject,
                    "WITHDRAWAL_HELD_FOR_REVIEW",
                    "TRANSACTION",
                    savedPendingTx.getId(),
                    "Withdrawal placed on HOLD for staff review. Reasons: " + String.join(", ", fraudResult.reasons()),
                    ipAddress
            );

            publishFraudNotification(
                    account.getCustomer().getUser().getId(),
                    "Withdrawal Under Review",
                    "Your withdrawal of INR " + request.amount()
                            + " is awaiting additional security review. "
                            + "No money has been deducted. Reference: "
                            + savedPendingTx.getId()
            );

            return new WithdrawalResponseDto(
                    savedPendingTx.getId(),
                    account.getAccountNumber(),
                    savedPendingTx.getAmount(),
                    savedPendingTx.getStatus(),
                    savedPendingTx.getCreatedAt()
            );
        }
        // ------------------------------------------------------------------

        // 12. Find bank's cash ledger account
        BankLedgerAccount cashAccount = bankLedgerAccountRepository
                .findByAccountCode("CASH_IN_HAND")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bank cash ledger account not found"
                ));

        // 13. Deduct amount from customer account
        account.setBalance(
                account.getBalance()
                        .subtract(request.amount())
        );

        // 14. Create transaction record
        Transaction transaction = new Transaction();

        transaction.setTransactionType(TransactionType.WITHDRAWAL);
        transaction.setFromAccount(account);
        transaction.setAmount(request.amount());
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(OffsetDateTime.now());

        // Attach evaluated risk score and status for auditability
        transaction.setFraudScore(fraudResult.riskScore());
        transaction.setFraudStatus(fraudResult.status());
        transaction.setFraudReasons(fraudResult.reasons());

        // Record the employee for branch withdrawals.
        // Customer/ATM withdrawals will have no employee.
        if (isBankStaff) {
            transaction.setEmployee(employee);
        }

        Transaction savedTransaction =
                transactionRepository.saveAndFlush(transaction);
        recordStaffWithdrawalVerification(
                savedTransaction, employee, request, keycloakSubject, ipAddress, isBankStaff
        );

        // Refresh transaction to retrieve generated values
        entityManager.refresh(savedTransaction);

        // Notify AML monitoring after this transaction commits.
        eventPublisher.publishEvent(
                new TransactionCompletedEvent(savedTransaction.getId())
        );

        // 15. Debit customer's account ledger
        LedgerEntry debitEntry = new LedgerEntry();

        debitEntry.setTransaction(savedTransaction);
        debitEntry.setAccount(account);
        debitEntry.setEntryType(LedgerEntryType.DEBIT);
        debitEntry.setAmount(request.amount());

        ledgerEntryRepository.save(debitEntry);

        // 16. Credit bank cash ledger
        LedgerEntry creditEntry = new LedgerEntry();

        creditEntry.setTransaction(savedTransaction);
        creditEntry.setBankLedgerAccount(cashAccount);
        creditEntry.setEntryType(LedgerEntryType.CREDIT);
        creditEntry.setAmount(request.amount());

        ledgerEntryRepository.save(creditEntry);

        // 17. Create withdrawal response
        WithdrawalResponseDto response = new WithdrawalResponseDto(
                savedTransaction.getId(),
                account.getAccountNumber(),
                savedTransaction.getAmount(),
                savedTransaction.getStatus(),
                savedTransaction.getCreatedAt()
        );

        // 18. Update idempotency record
        IdempotencyRecord idempotencyRecord =
                idempotencyRecordRepository
                        .findByUserIdAndOperationTypeAndIdempotencyKey(
                                user.getId(),
                                "WITHDRAWAL",
                                idempotencyKey
                        )
                        .orElseThrow(() -> new IllegalStateException(
                                "Idempotency record not found"
                        ));

        idempotencyRecord.setTransactionId(
                savedTransaction.getId()
        );

        idempotencyRecord.setStatus("COMPLETED");

        idempotencyRecord.setUpdatedAt(
                OffsetDateTime.now()
        );

        idempotencyRecordRepository.save(
                idempotencyRecord
        );

        // 19. Record withdrawal in audit logs
        String description = "Withdrawal of "
                + request.amount()
                + " INR from account "
                + account.getAccountNumber();

        auditLogService.logAction(
                keycloakSubject,
                "WITHDRAWAL_COMPLETED",
                "TRANSACTION",
                savedTransaction.getId(),
                description,
                ipAddress
        );

        // 20. Notify the customer about the successful withdrawal
        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        account.getCustomer().getUser().getId(),
                        "Withdrawal Successful",
                        "Your account ending "
                                + account.getAccountNumber()
                                .substring(account.getAccountNumber().length() - 4)
                                + " has been debited with INR "
                                + request.amount()
                                + ".",
                        NotificationType.TRANSACTION
                )
        );

        // 21. Return withdrawal response
        return response;
    }

    // =========================================================
    // TRANSACTION HISTORY
    // =========================================================

    @Transactional(readOnly = true)
    public Page<TransactionHistoryResponseDto> getMyTransactionHistory(
            String keycloakSubject,
            Pageable pageable
    ) {
        User user = userRepository
                .findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        Customer customer = customerRepository
                .findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));

        List<Account> accounts = accountRepository
                .findByCustomerId(customer.getId());

        List<UUID> accountIds = accounts.stream()
                .map(Account::getId)
                .toList();

        // If the customer has no accounts, return an empty page
        if (accountIds.isEmpty()) {
            return Page.empty(pageable);
        }

        Page<Transaction> transactions =
                transactionRepository.findTransactionsByAccountIds(
                        accountIds,
                        pageable
                );

        return transactions.map(this::mapToTransactionHistoryResponse);
    }

    @Transactional
    public Page<TransactionHistoryResponseDto> getAccountTransactionHistory(
            String accountNumber,
            String keycloakSubject,
            Pageable pageable,
            String ipAddress
    ) {
        User user = userRepository
                .findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        // Find the requested account
        Account account = accountRepository
                .findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"
                ));

        // CUSTOMER: Verify that the account belongs to them
        if ("CUSTOMER".equals(user.getRole())) {

            Customer customer = customerRepository
                    .findByUser_Id(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Customer profile not found"
                    ));

            if (!account.getCustomer().getId().equals(customer.getId())) {
                throw new AccessDeniedException(
                        "You are not allowed to view this account's transactions"
                );
            }

        }
        // BANK_STAFF: Verify employee exists and is active
        else if ("BANK_STAFF".equals(user.getRole())) {

            Employee employee = employeeRepository
                    .findByUserId(user.getId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Employee profile not found"
                    ));

            if (!"ACTIVE".equals(employee.getStatus())) {
                throw new AccessDeniedException(
                        "Inactive bank staff cannot view transaction history"
                );
            }

            auditLogService.logAction(
                    keycloakSubject,
                    "STAFF_ACCOUNT_TRANSACTION_HISTORY_VIEWED",
                    "ACCOUNT",
                    account.getId(),
                    "Bank staff accessed transaction history for account ending "
                            + account.getAccountNumber().substring(
                            Math.max(0, account.getAccountNumber().length() - 4)
                    ),
                    ipAddress
            );

        }
        // Other roles are not allowed
        else {
            throw new AccessDeniedException(
                    "You are not allowed to view transaction history"
            );
        }

        Page<Transaction> transactions =
                transactionRepository.findTransactionsByAccountNumber(
                        accountNumber,
                        pageable
                );

        return transactions.map(this::mapToTransactionHistoryResponse);
    }


    // Convert Transaction entity into response DTO
    private TransactionHistoryResponseDto mapToTransactionHistoryResponse(
            Transaction transaction
    ) {

        String fromAccountNumber = transaction.getFromAccount() != null
                ? transaction.getFromAccount().getAccountNumber()
                : null;

        String toAccountNumber = transaction.getToAccount() != null
                ? transaction.getToAccount().getAccountNumber()
                : null;

        return new TransactionHistoryResponseDto(
                transaction.getId(),
                transaction.getTransactionType(),
                fromAccountNumber,
                toAccountNumber,
                transaction.getAmount(),
                transaction.getStatus(),
                transaction.getFraudStatus(),
                transaction.getCreatedAt()
        );
    }

    private void recordStaffWithdrawalVerification(
            Transaction transaction,
            Employee employee,
            WithdrawalRequestDto request,
            String keycloakSubject,
            String ipAddress,
            boolean isBankStaff
    ) {
        if (!isBankStaff) {
            return;
        }

        StaffWithdrawalVerification verification = new StaffWithdrawalVerification();
        verification.setTransaction(transaction);
        verification.setEmployee(employee);
        verification.setVerificationMethod(request.verificationMethod());
        verification.setIdentityVerified(true);
        verification.setVerificationReference(
                request.verificationReference() == null
                        || request.verificationReference().isBlank()
                        ? null
                        : request.verificationReference().trim()
        );
        verification.setVerificationNotes(request.verificationNotes().trim());
        verification.setIpAddress(ipAddress);
        staffWithdrawalVerificationRepository.save(verification);

        auditLogService.logAction(
                keycloakSubject,
                "TELLER_CUSTOMER_IDENTITY_VERIFIED",
                "TRANSACTION",
                transaction.getId(),
                "Bank staff recorded customer identity verification using "
                        + request.verificationMethod()
                        + ". The verification reference is stored separately.",
                ipAddress
        );
    }

    // =========================================================
    // REQUEST HASH
    // =========================================================

    private String generateRequestHash(
            String accountNumber,
            BigDecimal amount
    ) {
        String requestData = accountNumber
                + "|"
                + amount.stripTrailingZeros().toPlainString();

        return generateRequestHash(requestData);
    }

    private String generateRequestHash(String requestData) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            byte[] hashBytes = digest.digest(
                    requestData.getBytes(StandardCharsets.UTF_8)
            );

            return java.util.HexFormat.of().formatHex(hashBytes);

        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(
                    "Could not generate request hash",
                    exception
            );
        }
    }

    @Transactional
    public void disburseLoan(
            Loan loan,
            String staffKeycloakSubject
    ) {

        // Find the authenticated staff user
        User user = userRepository.findByKeycloakSubject(staffKeycloakSubject)
                .orElseThrow(() ->
                        new RuntimeException("User not found"));

        // Find the employee profile linked to the staff user
        Employee employee = employeeRepository.findByUserId(user.getId())
                .orElseThrow(() ->
                        new RuntimeException("Employee profile not found"));

        // Ensure the employee is active
        if (!"ACTIVE".equals(employee.getStatus())) {
            throw new RuntimeException("Employee is not active");
        }

        // Get the customer's account
        Account account = loan.getDisbursementAccount();

        // Ensure the account is active
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new RuntimeException("Customer account is not active");
        }

        // Get the approved loan amount
        BigDecimal amount = loan.getApprovedAmount();

        // Find the bank's loan receivable ledger account
        BankLedgerAccount loansReceivable =
                bankLedgerAccountRepository.findByAccountCode("LOANS_RECEIVABLE")
                        .orElseThrow(() ->
                                new RuntimeException(
                                        "LOANS_RECEIVABLE ledger account not found"));

        // Credit the customer's account balance
        account.setBalance(account.getBalance().add(amount));

        // Create the loan disbursement transaction
        Transaction transaction = new Transaction();

        transaction.setTransactionType(TransactionType.LOAN_DISBURSEMENT);
        transaction.setEmployee(employee);
        transaction.setToAccount(account);
        transaction.setAmount(amount);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(OffsetDateTime.now());

        transaction = transactionRepository.save(transaction);

        // Debit the bank's loan receivable ledger account
        LedgerEntry debitEntry = new LedgerEntry();

        debitEntry.setTransaction(transaction);
        debitEntry.setBankLedgerAccount(loansReceivable);
        debitEntry.setEntryType(LedgerEntryType.DEBIT);
        debitEntry.setAmount(amount);

        ledgerEntryRepository.save(debitEntry);

        // Credit the customer's account ledger
        LedgerEntry creditEntry = new LedgerEntry();

        creditEntry.setTransaction(transaction);
        creditEntry.setAccount(account);
        creditEntry.setEntryType(LedgerEntryType.CREDIT);
        creditEntry.setAmount(amount);

        ledgerEntryRepository.save(creditEntry);
    }

    @Transactional
    public TransactionHistoryResponseDto repayLoan(
            String keycloakSubject,
            LoanRepaymentRequestDto request,
            String idempotencyKey,
            String ipAddress
    ) {
        // Validate the idempotency key before processing the repayment.
        if (idempotencyKey == null
                || idempotencyKey.isBlank()
                || idempotencyKey.length() > 100) {
            throw new IllegalArgumentException(
                    "A valid Idempotency-Key is required"
            );
        }

        // Find the authenticated user.
        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() ->
                        new ResourceNotFoundException("User not found"));

        if (!"ACTIVE".equals(user.getStatus())
                || !"CUSTOMER".equals(user.getRole())) {
            throw new AccessDeniedException(
                    "Only active customers can repay loans"
            );
        }

        // Find the customer linked to the user.
        Customer customer = customerRepository.findByUserId(user.getId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Customer profile not found"));

        // The loan and repayment account uniquely identify this EMI request.
        String requestHash = generateRequestHash(
                request.loanId()
                        + "|"
                        + request.accountId()
                        + "|"
                        + request.repaymentMode()
        );

        int inserted = idempotencyRecordRepository.insertIfAbsent(
                user.getId(),
                idempotencyKey,
                "LOAN_REPAYMENT",
                requestHash
        );

        if (inserted == 0) {
            IdempotencyRecord existingRecord = idempotencyRecordRepository
                    .findByUserIdAndOperationTypeAndIdempotencyKey(
                            user.getId(),
                            "LOAN_REPAYMENT",
                            idempotencyKey
                    )
                    .orElseThrow(() -> new IllegalStateException(
                            "Could not retrieve the existing loan repayment request"
                    ));

            if (!existingRecord.getRequestHash().equals(requestHash)) {
                throw new IllegalStateException(
                        "Idempotency key was already used for a different loan repayment request"
                );
            }

            if (!"COMPLETED".equals(existingRecord.getStatus())
                    || existingRecord.getTransactionId() == null) {
                throw new IllegalStateException(
                        "Loan repayment request is still being processed"
                );
            }

            Transaction originalTransaction = transactionRepository
                    .findById(existingRecord.getTransactionId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Original loan repayment transaction not found"
                    ));

            return mapToTransactionHistoryResponse(originalTransaction);
        }

        // Lock the loan while processing repayment
        Loan loan = loanRepository.findByIdForUpdate(request.loanId())
                .orElseThrow(() ->
                        new ResourceNotFoundException("Loan not found"));

        // Ensure the loan belongs to the authenticated customer
        if (!loan.getCustomer().getId().equals(customer.getId())) {
            throw new AccessDeniedException(
                    "You cannot repay another customer's loan");
        }

        // Defaulted loans may receive regular EMI repayments or be fully
        // foreclosed, provided the complete settlement amount is collected.
        boolean isDefaultedLoan = loan.getStatus() == LoanStatus.DEFAULTED;
        boolean isRegularEmiRepayment =
                request.repaymentMode() == LoanRepaymentMode.EMI;
        boolean isForeclosure =
                request.repaymentMode() == LoanRepaymentMode.FORECLOSURE;

        boolean isRepayableLoan =
                loan.getStatus() == LoanStatus.DISBURSED
                        || loan.getStatus() == LoanStatus.ACTIVE
                        || (isDefaultedLoan
                        && (isRegularEmiRepayment || isForeclosure));

        if (!isRepayableLoan) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    isDefaultedLoan
                            ? "Defaulted loans support regular EMI repayment or full foreclosure only"
                            : "Only disbursed, active or eligible defaulted loans can be repaid"
            );
        }

        // Ensure the loan has an outstanding principal
        if (loan.getOutstandingAmount() == null
                || loan.getOutstandingAmount().compareTo(BigDecimal.ZERO) <= 0) {
            throw new RuntimeException("This loan has no outstanding balance");
        }

        // Find and lock the repayment account
        Account account = accountRepository.findByIdForUpdate(
                request.accountId()
        ).orElseThrow(() ->
                new ResourceNotFoundException("Account not found"));

        // Ensure the account belongs to the authenticated customer
        if (!account.getCustomer().getId().equals(customer.getId())) {
            throw new AccessDeniedException(
                    "You cannot use another customer's account");
        }

        // Ensure the account is active
        if (account.getStatus() != AccountStatus.ACTIVE) {
            throw new RuntimeException("Account is not active");
        }

        // Every customer-initiated loan repayment, including foreclosure,
        // must be authorized with the customer's transaction PIN.
        // The PIN is deliberately excluded from the idempotency request hash.
        transactionPinService.validatePin(
                customer.getId(),
                request.transactionPin()
        );
        transactionPinService.lockPinStateForTransaction(customer.getId());

        // Get the loan's repayment schedule
        List<LoanRepaymentSchedule> schedules =
                loanRepaymentScheduleRepository
                        .findByLoanIdOrderByEmiNumberAscForUpdate(loan.getId());

        if (request.repaymentMode() == LoanRepaymentMode.FORECLOSURE) {
            return processLoanForeclosure(
                    user,
                    loan,
                    account,
                    schedules,
                    keycloakSubject,
                    idempotencyKey,
                    ipAddress
            );
        }

        // Use the same configured timezone as the delinquency scheduler so
        // repayment processing and overdue detection agree on the business date.
        LocalDate today = LocalDate.now(ZoneId.of(loanDelinquencyZone));

        for (LoanRepaymentSchedule schedule : schedules) {
            if (schedule.getStatus() == RepaymentScheduleStatus.PENDING
                    && schedule.getDueDate().isBefore(today)) {

                schedule.setStatus(RepaymentScheduleStatus.OVERDUE);

                // Save the updated overdue status
                loanRepaymentScheduleRepository.save(schedule);
            }
        }

        // Find the next unpaid EMI
        LoanRepaymentSchedule nextSchedule = schedules.stream()
                .filter(schedule ->
                        schedule.getStatus() == RepaymentScheduleStatus.PENDING
                                || schedule.getStatus() == RepaymentScheduleStatus.OVERDUE)
                .findFirst()
                .orElseThrow(() ->
                        new ResponseStatusException(
                                HttpStatus.BAD_REQUEST,
                                "All loan installments have already been paid"
                        ));

        // A late charge is assessed once for an overdue installment.
        // Create it here as a safeguard if repayment happens before the daily scheduler.
        LoanLatePaymentCharge latePaymentCharge = null;
        BigDecimal lateFeeAmount = BigDecimal.ZERO.setScale(2);
        if (nextSchedule.getStatus() == RepaymentScheduleStatus.OVERDUE) {
            latePaymentCharge = loanLatePaymentChargeRepository
                    .findByRepaymentScheduleId(nextSchedule.getId())
                    .orElseGet(() -> {
                        LoanLatePaymentCharge charge = new LoanLatePaymentCharge();
                        charge.setLoan(loan);
                        charge.setRepaymentSchedule(nextSchedule);
                        charge.setChargePercentage(lateFeePercentage);
                        BigDecimal calculatedFee = nextSchedule.getScheduledEmi()
                                .multiply(lateFeePercentage)
                                .divide(new BigDecimal("100"), 2, RoundingMode.HALF_UP);
                        charge.setAmount(calculatedFee.max(new BigDecimal("0.01")));
                        charge.setStatus(LatePaymentChargeStatus.OUTSTANDING);
                        return loanLatePaymentChargeRepository.save(charge);
                    });

            if (latePaymentCharge.getStatus() == LatePaymentChargeStatus.OUTSTANDING) {
                lateFeeAmount = latePaymentCharge.getAmount();
            }
        }

        // Keep the EMI components separate from the late fee.
        BigDecimal emiPayment = nextSchedule.getScheduledEmi();
        BigDecimal totalPayment = emiPayment.add(lateFeeAmount).setScale(2, RoundingMode.HALF_UP);
        BigDecimal principalPaid = nextSchedule.getPrincipalDue();
        BigDecimal interestDue = nextSchedule.getInterestDue();

        // Ensure the scheduled principal does not exceed the remaining loan balance
        if (principalPaid.compareTo(loan.getOutstandingAmount()) > 0) {
            throw new RuntimeException(
                    "Scheduled principal exceeds the outstanding loan balance");
        }

        // Ensure the account has enough balance for the repayment
        if (account.getBalance().compareTo(totalPayment) < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Insufficient account balance for the EMI and any applicable late fee"
            );
        }

        // Calculate remaining principal
        BigDecimal remainingPrincipal = loan.getOutstandingAmount()
                .subtract(principalPaid)
                .setScale(2, RoundingMode.HALF_UP);

        // Update the loan's outstanding principal
        loan.setOutstandingAmount(remainingPrincipal);

        // Close a fully repaid loan. A partial repayment must not
        // automatically remove a loan's DEFAULTED status.
        if (remainingPrincipal.compareTo(BigDecimal.ZERO) == 0) {
            loan.setStatus(LoanStatus.CLOSED);
        } else if (isDefaultedLoan) {
            loan.setStatus(LoanStatus.DEFAULTED);
        } else {
            loan.setStatus(LoanStatus.ACTIVE);
        }

        // Deduct the repayment from the customer's account
        account.setBalance(
                account.getBalance().subtract(totalPayment)
        );

        // Create the loan repayment transaction
        Transaction transaction = new Transaction();
        transaction.setTransactionType(TransactionType.LOAN_REPAYMENT);
        transaction.setFromAccount(account);
        transaction.setAmount(totalPayment);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(OffsetDateTime.now());

        // Save the transaction
        transaction = transactionRepository.saveAndFlush(transaction);

        // Mark this idempotency record complete in the same transaction.
        IdempotencyRecord idempotencyRecord = idempotencyRecordRepository
                .findByUserIdAndOperationTypeAndIdempotencyKey(
                        user.getId(),
                        "LOAN_REPAYMENT",
                        idempotencyKey
                )
                .orElseThrow(() -> new IllegalStateException(
                        "Loan repayment idempotency record not found"
                ));

        idempotencyRecord.setTransactionId(transaction.getId());
        idempotencyRecord.setStatus("COMPLETED");
        idempotencyRecord.setUpdatedAt(OffsetDateTime.now());
        idempotencyRecordRepository.save(idempotencyRecord);

        // Find the bank's loan receivable ledger account
        BankLedgerAccount loansReceivable = bankLedgerAccountRepository
                .findByAccountCode("LOANS_RECEIVABLE")
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Loans receivable ledger account not found"));

        // Find the bank's interest income ledger account
        BankLedgerAccount interestIncome = bankLedgerAccountRepository
                .findByAccountCode("INTEREST_INCOME")
                .orElseThrow(() ->
                        new ResourceNotFoundException(
                                "Interest income ledger account not found"));

        // Debit the customer's account
        LedgerEntry customerDebit = new LedgerEntry();
        customerDebit.setTransaction(transaction);
        customerDebit.setAccount(account);
        customerDebit.setEntryType(LedgerEntryType.DEBIT);
        customerDebit.setAmount(totalPayment);

        ledgerEntryRepository.save(customerDebit);

        // Credit the bank's loan receivable account
        LedgerEntry loanCredit = new LedgerEntry();
        loanCredit.setTransaction(transaction);
        loanCredit.setBankLedgerAccount(loansReceivable);
        loanCredit.setEntryType(LedgerEntryType.CREDIT);
        loanCredit.setAmount(principalPaid);

        ledgerEntryRepository.save(loanCredit);

        // Credit the bank's interest income ledger account
        LedgerEntry interestCredit = new LedgerEntry();
        interestCredit.setTransaction(transaction);
        interestCredit.setBankLedgerAccount(interestIncome);
        interestCredit.setEntryType(LedgerEntryType.CREDIT);
        interestCredit.setAmount(interestDue);

        ledgerEntryRepository.save(interestCredit);

        // Credit the bank's late-fee income account when this EMI had a late charge.
        if (lateFeeAmount.compareTo(BigDecimal.ZERO) > 0) {
            BankLedgerAccount lateFeeIncome = bankLedgerAccountRepository
                    .findByAccountCode("LATE_FEE_INCOME")
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Late fee income ledger account not found"));

            LedgerEntry lateFeeCredit = new LedgerEntry();
            lateFeeCredit.setTransaction(transaction);
            lateFeeCredit.setBankLedgerAccount(lateFeeIncome);
            lateFeeCredit.setEntryType(LedgerEntryType.CREDIT);
            lateFeeCredit.setAmount(lateFeeAmount);
            ledgerEntryRepository.save(lateFeeCredit);

            latePaymentCharge.setStatus(LatePaymentChargeStatus.PAID);
            latePaymentCharge.setPaidAt(OffsetDateTime.now());
            latePaymentCharge.setTransaction(transaction);
            loanLatePaymentChargeRepository.save(latePaymentCharge);
        }

        // Create the loan repayment history record
        LoanRepayment repayment = new LoanRepayment();
        repayment.setLoan(loan);
        repayment.setTransaction(transaction);
        repayment.setAmount(totalPayment);
        repayment.setPrincipalPaid(principalPaid);
        repayment.setInterestPaid(interestDue);
        repayment.setLateFeePaid(lateFeeAmount);
        repayment.setOutstandingBalance(remainingPrincipal);
        repayment.setRepaymentDate(OffsetDateTime.now());

        // Save the repayment record
        loanRepaymentRepository.save(repayment);

        // Mark the EMI schedule as paid
        nextSchedule.setStatus(RepaymentScheduleStatus.PAID);
        nextSchedule.setPaidAt(OffsetDateTime.now());

        loanRepaymentScheduleRepository.save(nextSchedule);

        // Save the updated account balance
        accountRepository.save(account);

        // Save the updated loan balance and status
        loanRepository.save(loan);

        // Record the successful loan repayment in audit logs
        String description = "Loan EMI repayment of "
                + emiPayment
                + " INR plus late fee of "
                + lateFeeAmount
                + " INR for loan "
                + loan.getId()
                + ", EMI number "
                + nextSchedule.getEmiNumber()
                + ", from account "
                + account.getAccountNumber();

        auditLogService.logAction(
                keycloakSubject,
                "LOAN_REPAYMENT_COMPLETED",
                "TRANSACTION",
                transaction.getId(),
                description,
                ipAddress
        );

        // Notify the customer about the successful loan repayment
        String notificationTitle;
        String notificationMessage;

        if (loan.getStatus() == LoanStatus.CLOSED) {

            notificationTitle = "Loan Fully Repaid";

            notificationMessage =
                    "Congratulations! Your final EMI payment of INR "
                            + emiPayment
                            + " plus late fee of INR "
                            + lateFeeAmount
                            + " was successful. Your loan has been fully repaid.";

        } else {

            notificationTitle = "Loan Repayment Successful";

            notificationMessage =
                    "Your EMI payment of INR "
                            + emiPayment
                            + " plus late fee of INR "
                            + lateFeeAmount
                            + " for EMI number "
                            + nextSchedule.getEmiNumber()
                            + " was successful. Remaining loan balance: INR "
                            + loan.getOutstandingAmount()
                            + ".";
        }

        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        loan.getCustomer().getUser().getId(),
                        notificationTitle,
                        notificationMessage,
                        NotificationType.LOAN
                )
        );

        // Return the completed repayment transaction
        return mapToTransactionHistoryResponse(transaction);
    }


    private TransactionHistoryResponseDto processLoanForeclosure(
            User user,
            Loan loan,
            Account account,
            List<LoanRepaymentSchedule> schedules,
            String keycloakSubject,
            String idempotencyKey,
            String ipAddress
    ) {

        // Validate the loan's financial information.
        if (loan.getDisbursedAt() == null
                || loan.getAnnualInterestRate() == null
                || loan.getAnnualInterestRate().compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException(
                    "Loan interest information is incomplete"
            );
        }

        BigDecimal outstandingPrincipal = loan.getOutstandingAmount()
                .setScale(2, RoundingMode.HALF_UP);

        if (outstandingPrincipal.compareTo(BigDecimal.ZERO) <= 0) {
            throw new IllegalStateException(
                    "Loan has no outstanding principal"
            );
        }

        // Use the same configured bank timezone as delinquency processing.
        ZoneId bankZone = ZoneId.of(loanDelinquencyZone);
        OffsetDateTime repaymentDate = OffsetDateTime.now(bankZone);
        LocalDate today = repaymentDate.toLocalDate();

        // A foreclosure can happen before the daily delinquency scheduler runs.
        // Mark past-due installments overdue and assess any missing late charges
        // before calculating the final settlement amount.
        List<LoanLatePaymentCharge> newlyAssessedCharges = new java.util.ArrayList<>();

        for (LoanRepaymentSchedule schedule : schedules) {
            boolean unpaidSchedule =
                    schedule.getStatus() == RepaymentScheduleStatus.PENDING
                            || schedule.getStatus() == RepaymentScheduleStatus.OVERDUE;

            if (!unpaidSchedule || !schedule.getDueDate().isBefore(today)) {
                continue;
            }

            if (schedule.getStatus() == RepaymentScheduleStatus.PENDING) {
                schedule.setStatus(RepaymentScheduleStatus.OVERDUE);
            }

            if (loanLatePaymentChargeRepository
                    .findByRepaymentScheduleId(schedule.getId())
                    .isEmpty()) {

                LoanLatePaymentCharge charge = new LoanLatePaymentCharge();
                charge.setLoan(loan);
                charge.setRepaymentSchedule(schedule);
                charge.setChargePercentage(lateFeePercentage);

                BigDecimal calculatedFee = schedule.getScheduledEmi()
                        .multiply(lateFeePercentage)
                        .divide(
                                new BigDecimal("100"),
                                2,
                                RoundingMode.HALF_UP
                        );

                charge.setAmount(calculatedFee.max(new BigDecimal("0.01")));
                charge.setStatus(LatePaymentChargeStatus.OUTSTANDING);
                newlyAssessedCharges.add(charge);
            }
        }

        // Persist any schedule transitions and charges assessed during foreclosure.
        if (!newlyAssessedCharges.isEmpty()) {
            loanLatePaymentChargeRepository.saveAll(newlyAssessedCharges);
        }
        loanRepaymentScheduleRepository.saveAll(schedules);

        // Include every unpaid late charge for this loan in the final settlement.
        List<LoanLatePaymentCharge> outstandingLateCharges =
                loanLatePaymentChargeRepository
                        .findByLoanIdAndStatusOrderByAssessedAtAsc(
                                loan.getId(),
                                LatePaymentChargeStatus.OUTSTANDING
                        );

        BigDecimal outstandingLateFees = outstandingLateCharges.stream()
                .map(LoanLatePaymentCharge::getAmount)
                .filter(java.util.Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(2, RoundingMode.HALF_UP);

        if (outstandingLateFees.compareTo(BigDecimal.ZERO) < 0) {
            throw new IllegalStateException(
                    "Outstanding late payment charges cannot be negative"
            );
        }

        // Find the last date on which loan interest was settled.
        OffsetDateTime lastInterestSettlement = loan.getDisbursedAt();

        for (LoanRepaymentSchedule schedule : schedules) {
            if (schedule.getStatus() == RepaymentScheduleStatus.PAID
                    && schedule.getPaidAt() != null
                    && schedule.getPaidAt().isAfter(lastInterestSettlement)) {

                lastInterestSettlement = schedule.getPaidAt();
            }
        }

        // Calculate elapsed calendar days using the configured bank timezone.
        LocalDate lastSettlementDate = lastInterestSettlement
                .atZoneSameInstant(bankZone)
                .toLocalDate();

        long elapsedDays = ChronoUnit.DAYS.between(
                lastSettlementDate,
                today
        );

        if (elapsedDays < 0) {
            throw new IllegalStateException(
                    "Invalid loan repayment dates"
            );
        }

        // Daily reducing-balance interest using an ACT/365 convention.
        BigDecimal accruedInterest = outstandingPrincipal
                .multiply(loan.getAnnualInterestRate())
                .multiply(BigDecimal.valueOf(elapsedDays))
                .divide(
                        BigDecimal.valueOf(36500),
                        2,
                        RoundingMode.HALF_UP
                );

        BigDecimal foreclosureAmount = outstandingPrincipal
                .add(accruedInterest)
                .add(outstandingLateFees)
                .setScale(2, RoundingMode.HALF_UP);

        // Check available account balance for principal, interest and late fees.
        if (account.getBalance().compareTo(foreclosureAmount) < 0) {
            throw new ResponseStatusException(
                    HttpStatus.BAD_REQUEST,
                    "Insufficient account balance for loan foreclosure. "
                            + "Required amount: INR " + foreclosureAmount
            );
        }

        // Deduct the complete foreclosure amount from the customer's account.
        account.setBalance(
                account.getBalance().subtract(foreclosureAmount)
        );

        // Close the loan after all outstanding dues have been collected.
        loan.setOutstandingAmount(BigDecimal.ZERO.setScale(2));
        loan.setStatus(LoanStatus.CLOSED);

        // Create the foreclosure transaction.
        Transaction transaction = new Transaction();
        transaction.setTransactionType(TransactionType.LOAN_REPAYMENT);
        transaction.setFromAccount(account);
        transaction.setAmount(foreclosureAmount);
        transaction.setStatus(TransactionStatus.COMPLETED);
        transaction.setCompletedAt(repaymentDate);

        transaction = transactionRepository.saveAndFlush(transaction);

        // Complete the idempotency record.
        IdempotencyRecord idempotencyRecord = idempotencyRecordRepository
                .findByUserIdAndOperationTypeAndIdempotencyKey(
                        user.getId(),
                        "LOAN_REPAYMENT",
                        idempotencyKey
                )
                .orElseThrow(() -> new IllegalStateException(
                        "Loan repayment idempotency record not found"
                ));

        idempotencyRecord.setTransactionId(transaction.getId());
        idempotencyRecord.setStatus("COMPLETED");
        idempotencyRecord.setUpdatedAt(repaymentDate);

        idempotencyRecordRepository.save(idempotencyRecord);

        // Retrieve bank ledger accounts.
        BankLedgerAccount loansReceivable = bankLedgerAccountRepository
                .findByAccountCode("LOANS_RECEIVABLE")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Loans receivable ledger account not found"
                ));

        BankLedgerAccount interestIncome = bankLedgerAccountRepository
                .findByAccountCode("INTEREST_INCOME")
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Interest income ledger account not found"
                ));

        BankLedgerAccount lateFeeIncome = null;
        if (outstandingLateFees.compareTo(BigDecimal.ZERO) > 0) {
            lateFeeIncome = bankLedgerAccountRepository
                    .findByAccountCode("LATE_FEE_INCOME")
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Late fee income ledger account not found"
                    ));
        }

        // Debit the customer's account for the complete foreclosure amount.
        LedgerEntry customerDebit = new LedgerEntry();
        customerDebit.setTransaction(transaction);
        customerDebit.setAccount(account);
        customerDebit.setEntryType(LedgerEntryType.DEBIT);
        customerDebit.setAmount(foreclosureAmount);
        ledgerEntryRepository.save(customerDebit);

        // Credit outstanding loan principal.
        LedgerEntry principalCredit = new LedgerEntry();
        principalCredit.setTransaction(transaction);
        principalCredit.setBankLedgerAccount(loansReceivable);
        principalCredit.setEntryType(LedgerEntryType.CREDIT);
        principalCredit.setAmount(outstandingPrincipal);
        ledgerEntryRepository.save(principalCredit);

        // Credit accrued interest.
        if (accruedInterest.compareTo(BigDecimal.ZERO) > 0) {
            LedgerEntry interestCredit = new LedgerEntry();
            interestCredit.setTransaction(transaction);
            interestCredit.setBankLedgerAccount(interestIncome);
            interestCredit.setEntryType(LedgerEntryType.CREDIT);
            interestCredit.setAmount(accruedInterest);
            ledgerEntryRepository.save(interestCredit);
        }

        // Credit late-fee income separately and mark each charge as paid.
        if (outstandingLateFees.compareTo(BigDecimal.ZERO) > 0) {
            LedgerEntry lateFeeCredit = new LedgerEntry();
            lateFeeCredit.setTransaction(transaction);
            lateFeeCredit.setBankLedgerAccount(lateFeeIncome);
            lateFeeCredit.setEntryType(LedgerEntryType.CREDIT);
            lateFeeCredit.setAmount(outstandingLateFees);
            ledgerEntryRepository.save(lateFeeCredit);

            for (LoanLatePaymentCharge charge : outstandingLateCharges) {
                charge.setStatus(LatePaymentChargeStatus.PAID);
                charge.setPaidAt(repaymentDate);
                charge.setTransaction(transaction);
            }

            loanLatePaymentChargeRepository.saveAll(outstandingLateCharges);
        }

        // Record foreclosure repayment history with the separate late-fee amount.
        LoanRepayment repayment = new LoanRepayment();
        repayment.setLoan(loan);
        repayment.setTransaction(transaction);
        repayment.setAmount(foreclosureAmount);
        repayment.setPrincipalPaid(outstandingPrincipal);
        repayment.setInterestPaid(accruedInterest);
        repayment.setLateFeePaid(outstandingLateFees);
        repayment.setOutstandingBalance(BigDecimal.ZERO.setScale(2));
        repayment.setRepaymentDate(repaymentDate);

        loanRepaymentRepository.save(repayment);

        // Cancel all remaining unpaid EMI schedules.
        for (LoanRepaymentSchedule schedule : schedules) {
            if (schedule.getStatus() == RepaymentScheduleStatus.PENDING
                    || schedule.getStatus() == RepaymentScheduleStatus.OVERDUE) {

                schedule.setStatus(RepaymentScheduleStatus.CANCELLED);
            }
        }

        loanRepaymentScheduleRepository.saveAll(schedules);

        // Persist updated account and loan.
        accountRepository.save(account);
        loanRepository.save(loan);

        // Record audit event.
        String description = "Loan foreclosure completed. "
                + "Principal: INR " + outstandingPrincipal
                + ", accrued interest: INR " + accruedInterest
                + ", outstanding late fees: INR " + outstandingLateFees
                + ", total payment: INR " + foreclosureAmount
                + ", loan ID: " + loan.getId();

        auditLogService.logAction(
                keycloakSubject,
                "LOAN_FORECLOSURE_COMPLETED",
                "TRANSACTION",
                transaction.getId(),
                description,
                ipAddress
        );

        // Notify customer.
        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        loan.getCustomer().getUser().getId(),
                        "Loan Successfully Foreclosed",
                        "Your loan has been fully repaid and closed. "
                                + "Total payment: INR " + foreclosureAmount
                                + ". Principal: INR " + outstandingPrincipal
                                + ". Accrued interest: INR " + accruedInterest
                                + ". Late fees: INR " + outstandingLateFees + ".",
                        NotificationType.LOAN
                )
        );

        return mapToTransactionHistoryResponse(transaction);
    }


    private void publishFraudNotification(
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

}