
package org.bank.bms.account.service;

import org.bank.bms.account.dto.AccountStatusUpdateRequestDto;
import org.bank.bms.account.dto.AccountStaffSummaryDto;
import org.bank.bms.account.dto.AccountResponseDto;
import org.bank.bms.account.dto.AccountReviewRequestDto;
import org.bank.bms.account.dto.CreateAccountRequestDto;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.transaction.repository.TransactionRepository;

import org.bank.bms.audit.service.AuditLogService;

import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;

import org.bank.bms.kyc.entity.KycSubmission;
import org.bank.bms.kyc.repository.KycSubmissionRepository;

import org.bank.bms.notification.entity.NotificationType;
import org.bank.bms.notification.event.NotificationRequestedEvent;
import org.springframework.context.ApplicationEventPublisher;

import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import jakarta.persistence.EntityManager;

import java.math.BigDecimal;
import java.security.SecureRandom;
import java.util.List;
import java.util.UUID;

@Service
public class AccountService {

    private final AccountRepository accountRepository;
    private final TransactionRepository transactionRepository;
    private final CustomerRepository customerRepository;
    private final UserRepository userRepository;
    private final KycSubmissionRepository kycSubmissionRepository;
    private final EntityManager entityManager;
    private final AuditLogService auditLogService;
    private final ApplicationEventPublisher eventPublisher;

    public AccountService(
            AccountRepository accountRepository,
            TransactionRepository transactionRepository,
            CustomerRepository customerRepository,
            UserRepository userRepository,
            KycSubmissionRepository kycSubmissionRepository,
            EntityManager entityManager,
            AuditLogService auditLogService,
            ApplicationEventPublisher eventPublisher
    ) {
        this.accountRepository = accountRepository;
        this.transactionRepository = transactionRepository;
        this.customerRepository = customerRepository;
        this.userRepository = userRepository;
        this.kycSubmissionRepository = kycSubmissionRepository;
        this.entityManager = entityManager;
        this.auditLogService = auditLogService;
        this.eventPublisher = eventPublisher;
    }

    // Create an account only after KYC verification
    @Transactional
    public AccountResponseDto createAccount(
            CreateAccountRequestDto request,
            String keycloakSubject,
            String ipAddress
    ) {
        Customer customer = getCustomerForUser(keycloakSubject);

        KycSubmission latestSubmission =
                kycSubmissionRepository
                        .findTopByCustomerIdOrderBySubmittedAtDesc(
                                customer.getId()
                        )
                        .orElseThrow(() -> new IllegalStateException(
                                "Account creation requires verified KYC"
                        ));

        if (!"VERIFIED".equals(latestSubmission.getStatus())) {
            throw new IllegalStateException(
                    "Account creation requires verified KYC"
            );
        }

        Account account = new Account();
        account.setCustomer(customer);
        account.setAccountType(request.accountType());
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.PENDING);
        account.setCurrency("INR");
        account.setAccountNumber(generateAccountNumber());

        Account savedAccount = accountRepository.saveAndFlush(account);

        entityManager.refresh(savedAccount);

        // Record account creation in audit logs
        auditLogService.logAction(
                keycloakSubject,
                "ACCOUNT_CREATED",
                "ACCOUNT",
                savedAccount.getId(),
                "Customer created a new account",
                ipAddress
        );

        // Notify customer that the account application was submitted
        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        savedAccount.getCustomer().getUser().getId(),
                        "Account Application Submitted",
                        "Your "
                                + savedAccount.getAccountType()
                                + " account application has been submitted successfully "
                                + "and is awaiting review.",
                        NotificationType.ACCOUNT
                )
        );

        return toResponseDto(savedAccount);
    }

    // Get all accounts belonging to the logged-in customer
    @Transactional(readOnly = true)
    public List<AccountResponseDto> getAccountsByCustomerId(
            UUID customerId,
            String keycloakSubject
    ) {
        Customer loggedInCustomer = getCustomerForUser(keycloakSubject);

        if (!loggedInCustomer.getId().equals(customerId)) {
            throw new AccessDeniedException(
                    "You are not authorized to view these accounts"
            );
        }

        return accountRepository.findByCustomerId(customerId)
                .stream()
                .map(this::toResponseDto)
                .toList();
    }

    // Get an account by its ID
    @Transactional(readOnly = true)
    public AccountResponseDto getAccountById(
            UUID accountId,
            String keycloakSubject
    ) {
        Customer loggedInCustomer = getCustomerForUser(keycloakSubject);

        Account account = accountRepository.findById(accountId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found with ID: " + accountId
                ));

        checkOwnership(account, loggedInCustomer);

        return toResponseDto(account);
    }

    // Get an account by its account number
    @Transactional(readOnly = true)
    public AccountResponseDto getAccountByNumber(
            String accountNumber,
            String keycloakSubject
    ) {
        Customer loggedInCustomer = getCustomerForUser(keycloakSubject);

        Account account = accountRepository.findByAccountNumber(accountNumber)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found"
                ));

        checkOwnership(account, loggedInCustomer);

        return toResponseDto(account);
    }

    // Bank Staff: list pending account applications with optional customer/account search.
    @Transactional
    public Page<AccountStaffSummaryDto> getStaffApplications(
            String staffSubject,
            String query,
            Pageable pageable,
            String ipAddress
    ) {
        requireActiveBankStaff(staffSubject);
        auditLogService.logAction(staffSubject, "ACCOUNT_APPLICATION_QUEUE_VIEWED", "ACCOUNT", null,
                "Bank staff viewed the pending account application queue", ipAddress);
        Page<Account> accounts = query == null || query.isBlank()
                ? accountRepository.findByStatusOrderByCreatedAtDesc(AccountStatus.PENDING, pageable)
                : accountRepository.searchByStatusForStaff(AccountStatus.PENDING, query.trim(), pageable);
        return accounts.map(this::toStaffSummaryDto);
    }

    // Bank Staff: search all customer accounts for account servicing.
    @Transactional
    public Page<AccountStaffSummaryDto> searchStaffAccounts(
            String staffSubject,
            String query,
            Pageable pageable,
            String ipAddress
    ) {
        requireActiveBankStaff(staffSubject);
        auditLogService.logAction(staffSubject, "STAFF_ACCOUNT_DIRECTORY_SEARCHED", "ACCOUNT", null,
                "Bank staff searched the customer account directory", ipAddress);
        Page<Account> accounts = query == null || query.isBlank()
                ? accountRepository.findAllForStaff(pageable)
                : accountRepository.searchAccountsForStaff(query.trim(), pageable);
        return accounts.map(this::toStaffSummaryDto);
    }

    // Bank Staff: open an account dossier and audit access to customer-linked account data.
    @Transactional
    public AccountStaffSummaryDto getStaffAccountDetails(
            UUID accountId,
            String staffSubject,
            String ipAddress
    ) {
        requireActiveBankStaff(staffSubject);
        Account account = accountRepository.findByIdForStaffDetails(accountId)
                .orElseThrow(() -> new ResourceNotFoundException("Account not found"));
        auditLogService.logAction(
                staffSubject,
                "STAFF_ACCOUNT_DETAILS_VIEWED",
                "ACCOUNT",
                accountId,
                "Bank staff accessed account details for customer support",
                ipAddress
        );
        return toStaffSummaryDto(account);
    }

    private void requireActiveBankStaff(String subject) {
        User staff = userRepository.findByKeycloakSubject(subject)
                .orElseThrow(() -> new ResourceNotFoundException("Staff user profile not found"));
        if (!"ACTIVE".equals(staff.getStatus()) || !"BANK_STAFF".equals(staff.getRole())) {
            throw new AccessDeniedException("Only active bank staff can access account operations");
        }
    }

    private AccountStaffSummaryDto toStaffSummaryDto(Account account) {
        Customer customer = account.getCustomer();
        return new AccountStaffSummaryDto(
                account.getId(), customer.getId(),
                (customer.getFirstName() + " " + customer.getLastName()).trim(),
                customer.getUser().getEmail(), customer.getPhone(),
                account.getAccountNumber(), account.getAccountType(), account.getBalance(),
                account.getStatus(), account.getCurrency(), account.getCreatedAt()
        );
    }

    // Find the database customer linked to the logged-in Keycloak user
    private Customer getCustomerForUser(String keycloakSubject) {

        User user = userRepository.findByKeycloakSubject(keycloakSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "User profile not found"
                ));

        return customerRepository.findByUser_Id(user.getId())
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Customer profile not found"
                ));
    }

    @Transactional(readOnly = true)
    public UUID getCustomerIdForUser(String keycloakSubject) {
        Customer customer = getCustomerForUser(keycloakSubject);
        return customer.getId();
    }

    // Prevent customers from accessing another customer's account
    private void checkOwnership(Account account, Customer customer) {

        if (!account.getCustomer().getId().equals(customer.getId())) {
            throw new AccessDeniedException(
                    "You are not authorized to view this account"
            );
        }
    }

    // Convert an Account entity into an API response
    private AccountResponseDto toResponseDto(Account account) {

        return new AccountResponseDto(
                account.getId(),
                account.getCustomer().getId(),
                account.getAccountNumber(),
                account.getAccountType(),
                account.getBalance(),
                account.getStatus(),
                account.getCurrency(),
                account.getCreatedAt()
        );
    }

    // Generate a unique 12-digit account number beginning with 10
    private String generateAccountNumber() {

        SecureRandom random = new SecureRandom();
        String accountNumber;

        do {
            accountNumber = "10" + String.format(
                    "%010d",
                    random.nextInt(1_000_000_000)
            );
        } while (accountRepository.existsByAccountNumber(accountNumber));

        return accountNumber;
    }

    // Approve or reject an account application
    @Transactional
    public AccountResponseDto reviewAccount(
            UUID accountId,
            AccountReviewRequestDto request,
            String reviewerSubject,
            String ipAddress
    ) {
        // Find the bank staff member in our database
        User reviewer = userRepository.findByKeycloakSubject(reviewerSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Reviewer user profile not found"
                ));

        // Check that the reviewer is active
        if (!"ACTIVE".equals(reviewer.getStatus())) {
            throw new AccessDeniedException(
                    "Inactive users cannot review account applications"
            );
        }

        // Check that the reviewer has the BANK_STAFF role
        if (!"BANK_STAFF".equals(reviewer.getRole())) {
            throw new AccessDeniedException(
                    "Only bank staff can review account applications"
            );
        }

        // Find the account application
        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found with ID: " + accountId
                ));

        // Only pending applications can be reviewed.
        if (account.getStatus() != AccountStatus.PENDING) {
            throw new IllegalStateException(
                    "Only pending accounts can be reviewed"
            );
        }

        if (request.decision() == AccountReviewRequestDto.AccountReviewDecision.REJECT
                && (request.reason() == null || request.reason().isBlank()
                || request.reason().trim().length() < 3
                || request.reason().trim().length() > 500)) {
            throw new IllegalArgumentException(
                    "A reason of at least 3 characters is required when rejecting an account application"
            );
        }

        // Apply the staff member's decision
        String auditAction;
        String description;

        if (request.decision()
                == AccountReviewRequestDto.AccountReviewDecision.APPROVE) {

            account.setStatus(AccountStatus.ACTIVE);

            auditAction = "ACCOUNT_APPROVED";
            description = "Bank staff approved account "
                    + account.getAccountNumber()
                    + (request.reason() == null || request.reason().isBlank()
                    ? ""
                    : ". Review note: " + request.reason().trim());

        } else {

            account.setStatus(AccountStatus.REJECTED);

            auditAction = "ACCOUNT_REJECTED";
            description = "Bank staff rejected account "
                    + account.getAccountNumber()
                    + ". Reason: " + request.reason().trim();
        }

        Account savedAccount = accountRepository.save(account);

        // Record the review action
        auditLogService.logAction(
                reviewerSubject,
                auditAction,
                "ACCOUNT",
                savedAccount.getId(),
                description,
                ipAddress
        );

        if (savedAccount.getStatus() == AccountStatus.ACTIVE) {

            eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            savedAccount.getCustomer().getUser().getId(),
                            "Account Approved",
                            "Your bank account has been approved and is now active.",
                            NotificationType.ACCOUNT
                    )
            );

        } else if (savedAccount.getStatus() == AccountStatus.REJECTED) {

            eventPublisher.publishEvent(
                    new NotificationRequestedEvent(
                            savedAccount.getCustomer().getUser().getId(),
                            "Account Rejected",
                            "Your bank account application has been rejected.",
                            NotificationType.ACCOUNT
                    )
            );
        }

        return toResponseDto(savedAccount);
    }

    // Freeze, unfreeze or close an account
    @Transactional
    public AccountResponseDto updateAccountStatus(
            UUID accountId,
            AccountStatusUpdateRequestDto request,
            String staffSubject,
            String ipAddress
    ) {
        if (request.reason() == null
                || request.reason().trim().length() < 3
                || request.reason().trim().length() > 500) {
            throw new IllegalArgumentException(
                    "A reason between 3 and 500 characters is required for account status changes"
            );
        }

        User staff = userRepository.findByKeycloakSubject(staffSubject)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Bank staff user profile not found"
                ));

        if (!"ACTIVE".equals(staff.getStatus())
                || !"BANK_STAFF".equals(staff.getRole())) {
            throw new AccessDeniedException(
                    "Only active bank staff can update account status"
            );
        }

        Account account = accountRepository.findByIdForUpdate(accountId)
                .orElseThrow(() -> new ResourceNotFoundException(
                        "Account not found with ID: " + accountId
                ));

        AccountStatus previousStatus = account.getStatus();
        String reason = request.reason().trim();
        String auditAction;
        String description;

        switch (request.action()) {
            case FREEZE -> {
                if (account.getStatus() != AccountStatus.ACTIVE) {
                    throw new IllegalStateException(
                            "Only active accounts can be frozen"
                    );
                }

                account.setStatus(AccountStatus.FROZEN);

                auditAction = "ACCOUNT_FROZEN";
                description = "Bank staff froze account "
                        + account.getAccountNumber();
            }

            case CLOSE -> {
                if (account.getStatus() != AccountStatus.ACTIVE
                        && account.getStatus() != AccountStatus.FROZEN) {
                    throw new IllegalStateException(
                            "Only active or frozen accounts can be closed"
                    );
                }

                if (account.getBalance().compareTo(BigDecimal.ZERO) != 0) {
                    throw new IllegalStateException(
                            "Account cannot be closed while a balance remains. "
                                    + "Please withdraw or transfer the remaining balance first."
                    );
                }

                if (transactionRepository.existsUnresolvedTransactionForAccount(accountId)) {
                    throw new IllegalStateException(
                            "Account cannot be closed while pending or held transactions exist. "
                                    + "Resolve all outstanding transactions first."
                    );
                }

                account.setStatus(AccountStatus.CLOSED);

                auditAction = "ACCOUNT_CLOSED";
                description = "Bank staff closed account "
                        + account.getAccountNumber();
            }

            case UNFREEZE -> {
                if (account.getStatus() != AccountStatus.FROZEN) {
                    throw new IllegalStateException(
                            "Only frozen accounts can be unfrozen"
                    );
                }

                account.setStatus(AccountStatus.ACTIVE);

                auditAction = "ACCOUNT_UNFROZEN";
                description = "Bank staff unfroze account "
                        + account.getAccountNumber();
            }

            default -> throw new IllegalStateException(
                    "Unsupported account status action"
            );
        }

        Account savedAccount = accountRepository.save(account);

        // Record the status change in audit logs
        auditLogService.logAction(
                staffSubject,
                auditAction,
                "ACCOUNT",
                savedAccount.getId(),
                "Account status changed from " + previousStatus + " to "
                        + savedAccount.getStatus() + ". " + description
                        + ". Reason: " + reason,
                ipAddress
        );

// Notify the customer about the account status change
        String notificationTitle;
        String notificationMessage;

        switch (request.action()) {
            case FREEZE -> {
                notificationTitle = "Account Frozen";
                notificationMessage =
                        "Your bank account ending "
                                + savedAccount.getAccountNumber()
                                .substring(savedAccount.getAccountNumber().length() - 4)
                                + " has been frozen.";
            }

            case UNFREEZE -> {
                notificationTitle = "Account Unfrozen";
                notificationMessage =
                        "Your bank account ending "
                                + savedAccount.getAccountNumber()
                                .substring(savedAccount.getAccountNumber().length() - 4)
                                + " is active again.";
            }

            case CLOSE -> {
                notificationTitle = "Account Closed";
                notificationMessage =
                        "Your bank account ending "
                                + savedAccount.getAccountNumber()
                                .substring(savedAccount.getAccountNumber().length() - 4)
                                + " has been closed.";
            }

            default -> throw new IllegalStateException(
                    "Unsupported account status action"
            );
        }

        eventPublisher.publishEvent(
                new NotificationRequestedEvent(
                        savedAccount.getCustomer().getUser().getId(),
                        notificationTitle,
                        notificationMessage,
                        NotificationType.ACCOUNT
                )
        );

        return toResponseDto(savedAccount);
    }
}
