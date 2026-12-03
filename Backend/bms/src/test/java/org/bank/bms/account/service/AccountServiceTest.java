package org.bank.bms.account.service;

import org.bank.bms.account.dto.AccountReviewRequestDto;
import org.bank.bms.account.dto.AccountStatusUpdateRequestDto;
import org.bank.bms.account.dto.CreateAccountRequestDto;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.audit.service.AuditLogService;
import org.bank.bms.exception.AccessDeniedException;
import org.bank.bms.exception.ResourceNotFoundException;
import org.bank.bms.kyc.entity.KycSubmission;
import org.bank.bms.kyc.repository.KycSubmissionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;

import jakarta.persistence.EntityManager;
import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class AccountServiceTest {

    @Mock
    private AccountRepository accountRepository;

    @Mock
    private TransactionRepository transactionRepository;

    @Mock
    private CustomerRepository customerRepository;

    @Mock
    private UserRepository userRepository;

    @Mock
    private KycSubmissionRepository kycSubmissionRepository;

    @Mock
    private EntityManager entityManager;

    @Mock
    private AuditLogService auditLogService;

    @Mock
    private ApplicationEventPublisher eventPublisher;

    @InjectMocks
    private AccountService accountService;

    @Test
    void createAccount_shouldThrowException_whenKycSubmissionDoesNotExist() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);
        user.setStatus("ACTIVE");
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        when(kycSubmissionRepository
                .findTopByCustomerIdOrderBySubmittedAtDesc(customerId))
                .thenReturn(Optional.empty());

        CreateAccountRequestDto request =
                new CreateAccountRequestDto(AccountType.SAVINGS);

        assertThrows(
                IllegalStateException.class,
                () -> accountService.createAccount(request, subject, "127.0.0.1")
        );

        verify(kycSubmissionRepository)
                .findTopByCustomerIdOrderBySubmittedAtDesc(customerId);

        verify(accountRepository, never()).saveAndFlush(any());
        verifyNoInteractions(entityManager);
    }

    @Test
    void createAccount_shouldThrowException_whenKycIsNotVerified() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);
        user.setStatus("ACTIVE");
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        KycSubmission submission = new KycSubmission();
        submission.setStatus("PENDING");
        submission.setSubmittedAt(OffsetDateTime.now());

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        when(kycSubmissionRepository
                .findTopByCustomerIdOrderBySubmittedAtDesc(customerId))
                .thenReturn(Optional.of(submission));

        CreateAccountRequestDto request =
                new CreateAccountRequestDto(AccountType.SAVINGS);

        assertThrows(
                IllegalStateException.class,
                () -> accountService.createAccount(request, subject, "127.0.0.1")
        );

        verify(accountRepository, never()).saveAndFlush(any());
        verifyNoInteractions(entityManager);
    }

    @Test
    void createAccount_shouldCreatePendingAccount_whenKycIsVerified() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);
        user.setStatus("ACTIVE");
        user.setRole("CUSTOMER");

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        KycSubmission submission = new KycSubmission();
        submission.setStatus("VERIFIED");
        submission.setSubmittedAt(OffsetDateTime.now());

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        when(kycSubmissionRepository
                .findTopByCustomerIdOrderBySubmittedAtDesc(customerId))
                .thenReturn(Optional.of(submission));

        when(accountRepository.existsByAccountNumber(anyString()))
                .thenReturn(false);

        when(accountRepository.saveAndFlush(any(Account.class)))
                .thenAnswer(invocation -> {
                    Account account = invocation.getArgument(0);
                    account.setId(accountId);
                    account.setAccountNumber("100123456789");
                    account.setCreatedAt(OffsetDateTime.now());
                    return account;
                });

        doAnswer(invocation -> null)
                .when(entityManager).refresh(any(Account.class));

        CreateAccountRequestDto request =
                new CreateAccountRequestDto(AccountType.SAVINGS);

        var response = accountService.createAccount(request, subject, "127.0.0.1");

        assertNotNull(response);
        assertEquals(accountId, response.id());
        assertEquals(customerId, response.customerId());
        assertEquals(AccountType.SAVINGS, response.accountType());
        assertEquals(BigDecimal.ZERO, response.balance());
        assertEquals(AccountStatus.PENDING, response.status());
        assertEquals("INR", response.currency());

        verify(accountRepository).saveAndFlush(any(Account.class));
        verify(entityManager).refresh(any(Account.class));
    }

    @Test
    void createAccount_shouldThrowException_whenUserProfileDoesNotExist() {
        String subject = "unknown-user-subject";

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.empty());

        CreateAccountRequestDto request =
                new CreateAccountRequestDto(AccountType.SAVINGS);

        assertThrows(
                ResourceNotFoundException.class,
                () -> accountService.createAccount(request, subject, "127.0.0.1")
        );

        verify(userRepository).findByKeycloakSubject(subject);

        verifyNoInteractions(
                customerRepository,
                kycSubmissionRepository,
                accountRepository,
                entityManager
        );
    }

    @Test
    void createAccount_shouldThrowException_whenCustomerProfileDoesNotExist() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);
        user.setStatus("ACTIVE");
        user.setRole("CUSTOMER");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.empty());

        CreateAccountRequestDto request =
                new CreateAccountRequestDto(AccountType.SAVINGS);

        assertThrows(
                ResourceNotFoundException.class,
                () -> accountService.createAccount(request, subject, "127.0.0.1")
        );

        verify(userRepository).findByKeycloakSubject(subject);
        verify(customerRepository).findByUser_Id(userId);

        verifyNoInteractions(
                kycSubmissionRepository,
                accountRepository,
                entityManager
        );
    }

    @Test
    void getAccountById_shouldThrowException_whenAccountDoesNotExist() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> accountService.getAccountById(accountId, subject)
        );

        verify(accountRepository).findById(accountId);
    }

    @Test
    void getAccountById_shouldThrowException_whenAccountBelongsToAnotherCustomer() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID anotherCustomerId = UUID.randomUUID();
        UUID accountId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        Customer loggedInCustomer = new Customer();
        loggedInCustomer.setId(customerId);
        loggedInCustomer.setUser(user);

        Customer anotherCustomer = new Customer();
        anotherCustomer.setId(anotherCustomerId);

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(anotherCustomer);
        account.setAccountNumber("100123456789");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(loggedInCustomer));

        when(accountRepository.findById(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(
                AccessDeniedException.class,
                () -> accountService.getAccountById(accountId, subject)
        );

        verify(accountRepository).findById(accountId);
    }

    @Test
    void getAccountByNumber_shouldThrowException_whenAccountDoesNotExist() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        String accountNumber = "100123456789";

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        when(accountRepository.findByAccountNumber(accountNumber))
                .thenReturn(Optional.empty());

        assertThrows(
                ResourceNotFoundException.class,
                () -> accountService.getAccountByNumber(accountNumber, subject)
        );

        verify(accountRepository).findByAccountNumber(accountNumber);
    }

    @Test
    void getAccountsByCustomerId_shouldReturnAccounts_whenCustomerOwnsProfile() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        Customer customer = new Customer();
        customer.setId(customerId);
        customer.setUser(user);

        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.PENDING);
        account.setCurrency("INR");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(customer));

        when(accountRepository.findByCustomerId(customerId))
                .thenReturn(List.of(account));

        var response = accountService.getAccountsByCustomerId(customerId, subject);

        assertEquals(1, response.size());
        assertEquals(account.getId(), response.get(0).id());
        assertEquals(customerId, response.get(0).customerId());
        assertEquals(AccountType.SAVINGS, response.get(0).accountType());
        assertEquals(AccountStatus.PENDING, response.get(0).status());

        verify(accountRepository).findByCustomerId(customerId);
    }

    @Test
    void getAccountsByCustomerId_shouldThrowException_whenCustomerDoesNotOwnProfile() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID ownCustomerId = UUID.randomUUID();
        UUID anotherCustomerId = UUID.randomUUID();

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        Customer loggedInCustomer = new Customer();
        loggedInCustomer.setId(ownCustomerId);
        loggedInCustomer.setUser(user);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));

        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(loggedInCustomer));

        assertThrows(
                AccessDeniedException.class,
                () -> accountService.getAccountsByCustomerId(
                        anotherCustomerId, subject)
        );

        verify(accountRepository, never()).findByCustomerId(any(UUID.class));
    }

    @Test
    void reviewAccount_shouldApproveAccount_whenStaffIsActiveAndAuthorized() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        User customerUser = new User("cust-sub", "cust@example.com");
        customerUser.setId(UUID.randomUUID());

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(customerUser);

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.PENDING);
        account.setCurrency("INR");

        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.APPROVE, "Reviewed after document verification");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(accountRepository.save(account)).thenReturn(account);

        var response = accountService.reviewAccount(
                accountId, request, staffSubject, "127.0.0.1");

        assertEquals(AccountStatus.ACTIVE, response.status());
        verify(accountRepository).save(account);
    }

    @Test
    void reviewAccount_shouldThrowException_whenUserIsNotBankStaff() {
        UUID accountId = UUID.randomUUID();
        String subject = "customer-subject";

        User customerUser = new User(subject, "customer@example.com");
        customerUser.setStatus("ACTIVE");
        customerUser.setRole("CUSTOMER");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(customerUser));

        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.APPROVE, "Reviewed after document verification");

        assertThrows(
                AccessDeniedException.class,
                () -> accountService.reviewAccount(
                        accountId, request, subject, "127.0.0.1")
        );

        verify(accountRepository, never()).findByIdForUpdate(any(UUID.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void reviewAccount_shouldThrowException_whenStaffIsInactive() {
        UUID accountId = UUID.randomUUID();
        String subject = "inactive-staff-subject";

        User staff = new User(subject, "staff@example.com");
        staff.setStatus("INACTIVE");
        staff.setRole("BANK_STAFF");

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(staff));

        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.APPROVE, "Reviewed after document verification");

        assertThrows(
                AccessDeniedException.class,
                () -> accountService.reviewAccount(
                        accountId, request, subject, "127.0.0.1")
        );

        verify(accountRepository, never()).findByIdForUpdate(any(UUID.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void reviewAccount_shouldRejectAccount_whenStaffRejectsApplication() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        User customerUser = new User("cust-sub", "cust@example.com");
        customerUser.setId(UUID.randomUUID());

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(customerUser);

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.PENDING);
        account.setCurrency("INR");

        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.REJECT, "Reviewed after document verification");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(accountRepository.save(account)).thenReturn(account);

        var response = accountService.reviewAccount(
                accountId, request, staffSubject, "127.0.0.1");

        assertEquals(AccountStatus.REJECTED, response.status());
        verify(accountRepository).save(account);
    }

    @Test
    void updateAccountStatus_shouldFreezeAccount_whenAccountIsActive() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        User customerUser = new User("cust-sub", "cust@example.com");
        customerUser.setId(UUID.randomUUID());

        Account account = new Account();
        account.setId(accountId);
        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(customerUser);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE, "Verified branch servicing reason");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        when(accountRepository.save(account)).thenReturn(account);

        var response = accountService.updateAccountStatus(
                accountId, request, staffSubject, "127.0.0.1");

        assertEquals(AccountStatus.FROZEN, response.status());
        verify(accountRepository).save(account);
    }

    @Test
    void updateAccountStatus_shouldCloseAccount_whenAccountIsActive() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        User customerUser = new User("cust-sub", "cust@example.com");
        customerUser.setId(UUID.randomUUID());

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(customerUser);

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.CLOSE, "Verified branch servicing reason");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));
        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);

        var response = accountService.updateAccountStatus(
                accountId, request, staffSubject, "127.0.0.1");

        assertEquals(AccountStatus.CLOSED, response.status());
        verify(accountRepository).save(account);
    }

    @Test
    void updateAccountStatus_shouldThrowException_whenAccountIsAlreadyFrozen() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.FROZEN);
        account.setCurrency("INR");

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE, "Verified branch servicing reason");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));
        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalStateException.class, () ->
                accountService.updateAccountStatus(accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateAccountStatus_shouldCloseAccount_whenAccountIsFrozen() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        User customerUser = new User("cust-sub", "cust@example.com");
        customerUser.setId(UUID.randomUUID());

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());
        customer.setUser(customerUser);

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.FROZEN);
        account.setCurrency("INR");

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.CLOSE, "Verified branch servicing reason");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));
        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));
        when(accountRepository.save(account)).thenReturn(account);

        var response = accountService.updateAccountStatus(
                accountId, request, staffSubject, "127.0.0.1");

        assertEquals(AccountStatus.CLOSED, response.status());
        verify(accountRepository).save(account);
    }

    @Test
    void updateAccountStatus_shouldThrowException_whenUserIsNotBankStaff() {
        UUID accountId = UUID.randomUUID();
        String userSubject = "customer-subject";

        User customerUser = new User(userSubject, "customer@example.com");
        customerUser.setStatus("ACTIVE");
        customerUser.setRole("CUSTOMER");

        when(userRepository.findByKeycloakSubject(userSubject))
                .thenReturn(Optional.of(customerUser));

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE, "Verified branch servicing reason");

        assertThrows(AccessDeniedException.class, () ->
                accountService.updateAccountStatus(
                        accountId, request, userSubject, "127.0.0.1"));

        verify(accountRepository, never()).findByIdForUpdate(any(UUID.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateAccountStatus_shouldThrowException_whenAccountDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE, "Verified branch servicing reason");

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                accountService.updateAccountStatus(
                        accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateAccountStatus_shouldThrowException_whenStaffUserDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "unknown-staff-subject";

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE, "Verified branch servicing reason");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                accountService.updateAccountStatus(
                        accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).findByIdForUpdate(any(UUID.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateAccountStatus_shouldThrowException_whenStaffIsInactive() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("INACTIVE");
        staff.setRole("BANK_STAFF");

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.FREEZE, "Verified branch servicing reason");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));

        assertThrows(AccessDeniedException.class, () ->
                accountService.updateAccountStatus(
                        accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).findByIdForUpdate(any(UUID.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateAccountStatus_shouldThrowException_whenAccountIsAlreadyClosed() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.CLOSED);
        account.setCurrency("INR");

        AccountStatusUpdateRequestDto request =
                new AccountStatusUpdateRequestDto(
                        AccountStatusUpdateRequestDto.AccountStatusAction.CLOSE, "Verified branch servicing reason");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));
        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalStateException.class, () ->
                accountService.updateAccountStatus(
                        accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void reviewAccount_shouldThrowException_whenStaffUserDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "unknown-staff-subject";

        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.APPROVE, "Reviewed after document verification");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                accountService.reviewAccount(
                        accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).findByIdForUpdate(any(UUID.class));
        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void getAccountByNumber_shouldThrowException_whenAccountBelongsToAnotherCustomer() {
        String subject = "test-customer-subject";
        UUID userId = UUID.randomUUID();
        UUID customerId = UUID.randomUUID();
        UUID anotherCustomerId = UUID.randomUUID();
        String accountNumber = "100123456789";

        User user = new User(subject, "test@example.com");
        user.setId(userId);

        Customer loggedInCustomer = new Customer();
        loggedInCustomer.setId(customerId);
        loggedInCustomer.setUser(user);

        Customer anotherCustomer = new Customer();
        anotherCustomer.setId(anotherCustomerId);

        Account account = new Account();
        account.setId(UUID.randomUUID());
        account.setCustomer(anotherCustomer);
        account.setAccountNumber(accountNumber);

        when(userRepository.findByKeycloakSubject(subject))
                .thenReturn(Optional.of(user));
        when(customerRepository.findByUser_Id(userId))
                .thenReturn(Optional.of(loggedInCustomer));
        when(accountRepository.findByAccountNumber(accountNumber))
                .thenReturn(Optional.of(account));

        assertThrows(AccessDeniedException.class, () ->
                accountService.getAccountByNumber(accountNumber, subject));

        verify(accountRepository).findByAccountNumber(accountNumber);
    }

    @Test
    void reviewAccount_shouldThrowException_whenAccountDoesNotExist() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));

        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.APPROVE, "Reviewed after document verification");

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class, () ->
                accountService.reviewAccount(
                        accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void reviewAccount_shouldThrowException_whenAccountIsNotPending() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");

        AccountReviewRequestDto request =
                new AccountReviewRequestDto(
                        AccountReviewRequestDto.AccountReviewDecision.APPROVE, "Reviewed after document verification");

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));

        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        assertThrows(IllegalStateException.class, () ->
                accountService.reviewAccount(accountId, request, staffSubject, "127.0.0.1"));

        verify(accountRepository, never()).save(any(Account.class));
    }

    @Test
    void updateAccountStatus_shouldRejectClosure_whenUnresolvedTransactionsExist() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        Customer customer = new Customer();
        customer.setId(UUID.randomUUID());

        Account account = new Account();
        account.setId(accountId);
        account.setCustomer(customer);
        account.setAccountNumber("100123456789");
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");

        AccountStatusUpdateRequestDto request = new AccountStatusUpdateRequestDto(
                AccountStatusUpdateRequestDto.AccountStatusAction.CLOSE,
                "Customer requested account closure"
        );

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));
        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));
        when(transactionRepository.existsUnresolvedTransactionForAccount(accountId))
                .thenReturn(true);

        IllegalStateException exception = assertThrows(
                IllegalStateException.class,
                () -> accountService.updateAccountStatus(
                        accountId, request, staffSubject, "127.0.0.1"
                )
        );

        assertTrue(exception.getMessage().contains("pending or held transactions"));
        verify(accountRepository, never()).save(any(Account.class));
        verify(auditLogService, never()).logAction(
                anyString(), anyString(), anyString(), any(), anyString(), anyString()
        );
    }


    @Test
    void reviewAccount_shouldRequireReason_whenRejectingApplication() {
        UUID accountId = UUID.randomUUID();
        String staffSubject = "bank-staff-subject";

        User staff = new User(staffSubject, "staff@example.com");
        staff.setStatus("ACTIVE");
        staff.setRole("BANK_STAFF");

        Account account = new Account();
        account.setId(accountId);
        account.setAccountNumber("100123456789");
        account.setStatus(AccountStatus.PENDING);

        AccountReviewRequestDto request = new AccountReviewRequestDto(
                AccountReviewRequestDto.AccountReviewDecision.REJECT,
                "   "
        );

        when(userRepository.findByKeycloakSubject(staffSubject))
                .thenReturn(Optional.of(staff));
        when(accountRepository.findByIdForUpdate(accountId))
                .thenReturn(Optional.of(account));

        IllegalArgumentException exception = assertThrows(
                IllegalArgumentException.class,
                () -> accountService.reviewAccount(
                        accountId, request, staffSubject, "127.0.0.1"
                )
        );

        assertTrue(exception.getMessage().contains("reason"));
        verify(accountRepository, never()).save(any(Account.class));
    }

}
