package org.bank.bms.transaction;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.transaction.TestTransaction;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.test.web.servlet.MockMvc;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.jwt;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class TransactionIntegrationTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @MockitoBean
    private JwtDecoder jwtDecoder;

    // SMTP is external to these transaction integration tests.
    @MockitoBean
    private JavaMailSender javaMailSender;

    private String subject;
    private User testUser;
    private Customer testCustomer;
    private Account account;

    @BeforeEach
    void setUp() {
        subject = "deposit-test-" + UUID.randomUUID();

        testUser = new User(
                subject,
                subject + "@example.com"
        );

        testUser = userRepository.saveAndFlush(testUser);

        testCustomer = new Customer(
                testUser,
                "Deposit",
                "Test",
                null,
                "9876543210",
                "Test Street",
                "Hyderabad",
                "500001"
        );
        // Transaction withdrawal and transfer requests require a configured PIN.
        // Use the same BCrypt hashing approach as TransactionPinService.
        testCustomer.setTransactionPinHash(new BCryptPasswordEncoder().encode("123456"));
        testCustomer.setPinFailedAttempts(0);

        testCustomer = customerRepository.saveAndFlush(testCustomer);

        account = new Account();
        account.setCustomer(testCustomer);
        account.setAccountNumber(
                "10" + UUID.randomUUID().toString().replace("-", "").substring(0, 10)
        );
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");

        account = accountRepository.saveAndFlush(account);

        // Commit the fixture rows before MockMvc invokes the service layer.
        // This guarantees the request can resolve the customer even if the
        // request processing uses a transaction independent of the test setup.
        TestTransaction.flagForCommit();
        TestTransaction.end();
        TestTransaction.start();

        // Reattach the committed fixtures to the fresh test transaction.
        testUser = userRepository.findById(testUser.getId()).orElseThrow();
        testCustomer = customerRepository.findByUser_Id(testUser.getId())
                .orElseThrow(() -> new AssertionError(
                        "Customer fixture is not linked to user " + testUser.getId()
                ));
        account = accountRepository.findById(account.getId()).orElseThrow();
    }

    @AfterEach
    void cleanUp() {
        // Roll back transaction effects produced by the test request.
        if (TestTransaction.isActive()) {
            TestTransaction.flagForRollback();
            TestTransaction.end();
        }

        // Remove only the committed fixture rows created by this test.
        if (testUser != null) {
            TestTransaction.start();
            if (account != null && account.getId() != null) {
                accountRepository.deleteById(account.getId());
            }
            if (testCustomer != null && testCustomer.getId() != null) {
                customerRepository.deleteById(testCustomer.getId());
            }
            userRepository.deleteById(testUser.getId());
            TestTransaction.flagForCommit();
            TestTransaction.end();
        }
    }

    private long countTransferTransactions() {
        return transactionRepository.findAll().stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .count();
    }

    @Test
    void depositMoney_shouldDepositAmountAndSaveTransaction() throws Exception {
        String idempotencyKey = "deposit-" + UUID.randomUUID();

        mockMvc.perform(post("/api/v1/transactions/deposit")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                    "accountNumber": "%s",
                                    "amount": 500.00
                                }
                                """.formatted(account.getAccountNumber())))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value(account.getAccountNumber()))
                .andExpect(jsonPath("$.amount").value(500.00))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        Account updatedAccount = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("500.00"), updatedAccount.getBalance());

        Transaction savedTransaction = transactionRepository.findAll().stream()
                .filter(t -> t.getTransactionType() == TransactionType.DEPOSIT)
                .filter(t -> t.getToAccount() != null && t.getToAccount().getAccountNumber().equals(account.getAccountNumber()))
                .findFirst()
                .orElseThrow();

        assertNotNull(savedTransaction.getId());
        assertEquals(new BigDecimal("500.00"), savedTransaction.getAmount());
        assertEquals(TransactionStatus.COMPLETED, savedTransaction.getStatus());
    }

    @Test
    void depositMoney_shouldNotDepositTwice_whenSameIdempotencyKeyIsUsed() throws Exception {
        String idempotencyKey = "deposit-retry-" + UUID.randomUUID();

        String requestBody = """
            {
                "accountNumber": "%s",
                "amount": 500.00
            }
            """.formatted(account.getAccountNumber());

        mockMvc.perform(post("/api/v1/transactions/deposit")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        mockMvc.perform(post("/api/v1/transactions/deposit")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        Account updatedAccount = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("500.00"), updatedAccount.getBalance());
    }

    @Test
    void withdrawMoney_shouldDeductAmountAndSaveTransaction() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        String idempotencyKey = "withdraw-test-" + UUID.randomUUID();

        String requestBody = """
            {
                "accountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber());

        mockMvc.perform(post("/api/v1/transactions/withdraw")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.accountNumber").value(account.getAccountNumber()))
                .andExpect(jsonPath("$.amount").value(300.00))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        Account updatedAccount = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("700.00"), updatedAccount.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        assertTrue(transactions.stream().anyMatch(t ->
                t.getTransactionType() == TransactionType.WITHDRAWAL
                        && t.getFromAccount() != null
                        && t.getFromAccount().getAccountNumber().equals(account.getAccountNumber())
                        && t.getAmount().compareTo(new BigDecimal("300.00")) == 0
                        && t.getStatus() == TransactionStatus.COMPLETED
        ));
    }

    @Test
    void withdrawMoney_shouldFail_whenBalanceIsInsufficient() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        String idempotencyKey = "withdraw-insufficient-" + UUID.randomUUID();

        String requestBody = """
            {
                "accountNumber": "%s",
                "amount": 1500.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber());

        mockMvc.perform(post("/api/v1/transactions/withdraw")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict());

        Account updatedAccount = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("1000.00"), updatedAccount.getBalance());
    }

    @Test
    void transferMoney_shouldTransferAmountAndSaveTransaction() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        Account receiverAccount = new Account();
        receiverAccount.setCustomer(account.getCustomer());
        receiverAccount.setAccountNumber("20" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        receiverAccount.setAccountType(AccountType.SAVINGS);
        receiverAccount.setBalance(new BigDecimal("500.00"));
        receiverAccount.setStatus(AccountStatus.ACTIVE);
        receiverAccount.setCurrency("INR");

        Account savedReceiverAccount = accountRepository.saveAndFlush(receiverAccount);
        String idempotencyKey = "transfer-test-" + UUID.randomUUID();

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber(), savedReceiverAccount.getAccountNumber());

        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.fromAccountNumber").value(account.getAccountNumber()))
                .andExpect(jsonPath("$.toAccountNumber").value(savedReceiverAccount.getAccountNumber()))
                .andExpect(jsonPath("$.amount").value(300.00))
                .andExpect(jsonPath("$.status").value("COMPLETED"));

        Account updatedSender = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("700.00"), updatedSender.getBalance());

        Account updatedReceiver = accountRepository.findByAccountNumber(savedReceiverAccount.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("800.00"), updatedReceiver.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        assertTrue(transactions.stream().anyMatch(t ->
                t.getTransactionType() == TransactionType.TRANSFER
                        && t.getFromAccount() != null
                        && t.getFromAccount().getAccountNumber().equals(account.getAccountNumber())
                        && t.getToAccount() != null
                        && t.getToAccount().getAccountNumber().equals(savedReceiverAccount.getAccountNumber())
                        && t.getAmount().compareTo(new BigDecimal("300.00")) == 0
                        && t.getStatus() == TransactionStatus.COMPLETED
        ));
    }

    @Test
    void transferMoney_shouldNotTransferTwice_whenSameIdempotencyKeyIsUsed() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        Account receiverAccount = new Account();
        receiverAccount.setCustomer(account.getCustomer());
        receiverAccount.setAccountNumber("20" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        receiverAccount.setAccountType(AccountType.SAVINGS);
        receiverAccount.setBalance(new BigDecimal("500.00"));
        receiverAccount.setStatus(AccountStatus.ACTIVE);
        receiverAccount.setCurrency("INR");

        Account savedReceiverAccount = accountRepository.saveAndFlush(receiverAccount);
        String idempotencyKey = "transfer-duplicate-" + UUID.randomUUID();

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber(), savedReceiverAccount.getAccountNumber());

        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk());

        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isOk());

        Account updatedSender = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("700.00"), updatedSender.getBalance());

        Account updatedReceiver = accountRepository.findByAccountNumber(savedReceiverAccount.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("800.00"), updatedReceiver.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        long transferCount = transactions.stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .filter(t -> t.getFromAccount() != null && t.getFromAccount().getAccountNumber().equals(account.getAccountNumber()))
                .filter(t -> t.getToAccount() != null && t.getToAccount().getAccountNumber().equals(savedReceiverAccount.getAccountNumber()))
                .count();

        assertEquals(1, transferCount);
    }

    @Test
    void transferMoney_shouldFail_whenBalanceIsInsufficient() throws Exception {
        account.setBalance(new BigDecimal("100.00"));
        accountRepository.saveAndFlush(account);

        Account receiverAccount = new Account();
        receiverAccount.setCustomer(account.getCustomer());
        receiverAccount.setAccountNumber("20" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        receiverAccount.setAccountType(AccountType.SAVINGS);
        receiverAccount.setBalance(new BigDecimal("500.00"));
        receiverAccount.setStatus(AccountStatus.ACTIVE);
        receiverAccount.setCurrency("INR");

        Account savedReceiverAccount = accountRepository.saveAndFlush(receiverAccount);
        String idempotencyKey = "transfer-insufficient-" + UUID.randomUUID();

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber(), savedReceiverAccount.getAccountNumber());
        long transferCountBefore = countTransferTransactions();


        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict());

        Account updatedSender = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("100.00"), updatedSender.getBalance());

        Account updatedReceiver = accountRepository.findByAccountNumber(savedReceiverAccount.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("500.00"), updatedReceiver.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        long transferCount = transactions.stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .count();

        assertEquals(transferCountBefore, transferCount);
    }

    @Test
    void transferMoney_shouldFail_whenSourceAndDestinationAreSameAccount() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        String idempotencyKey = "transfer-same-account-" + UUID.randomUUID();

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber(), account.getAccountNumber());
        long transferCountBefore = countTransferTransactions();


        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", idempotencyKey)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict());

        Account updatedAccount = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("1000.00"), updatedAccount.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        long transferCount = transactions.stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .count();

        assertEquals(transferCountBefore, transferCount);
    }


    @Test
    void transferMoney_shouldFail_whenSourceAccountBelongsToAnotherCustomer() throws Exception {
        String anotherSubject = "another-user-" + UUID.randomUUID();

        User anotherUser = new User(anotherSubject, anotherSubject + "@example.com");
        anotherUser = userRepository.saveAndFlush(anotherUser);

        Customer anotherCustomer = new Customer(
                anotherUser,
                "Another",
                "Customer",
                null,
                "9876543211",
                "Another Street",
                "Hyderabad",
                "500002"
        );
        anotherCustomer = customerRepository.saveAndFlush(anotherCustomer);

        Account anotherAccount = new Account();
        anotherAccount.setCustomer(anotherCustomer);
        anotherAccount.setAccountNumber(
                "20" + UUID.randomUUID().toString().replace("-", "").substring(0, 10)
        );
        anotherAccount.setAccountType(AccountType.SAVINGS);
        anotherAccount.setBalance(new BigDecimal("1000.00"));
        anotherAccount.setStatus(AccountStatus.ACTIVE);
        anotherAccount.setCurrency("INR");

        anotherAccount = accountRepository.saveAndFlush(anotherAccount);

        String requestBody = """
        {
            "fromAccountNumber": "%s",
            "toAccountNumber": "%s",
            "amount": 300.00,
            "transactionPin": "123456"
        }
        """.formatted(
                anotherAccount.getAccountNumber(),
                account.getAccountNumber()
        );

        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isForbidden());

        Account updatedAnotherAccount = accountRepository
                .findByAccountNumber(anotherAccount.getAccountNumber())
                .orElseThrow();

        assertEquals(
                0,
                updatedAnotherAccount.getBalance().compareTo(new BigDecimal("1000.00"))
        );

        Account updatedAccount = accountRepository
                .findByAccountNumber(account.getAccountNumber())
                .orElseThrow();

        assertEquals(0, updatedAccount.getBalance().compareTo(BigDecimal.ZERO));
    }


    @Test
    void transferMoney_shouldFail_whenDestinationAccountDoesNotExist() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        String nonExistingAccountNumber = "99" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber(), nonExistingAccountNumber);
        long transferCountBefore = countTransferTransactions();


        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isNotFound());

        Account updatedAccount = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("1000.00"), updatedAccount.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        long transferCount = transactions.stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .count();

        assertEquals(transferCountBefore, transferCount);
    }

    @Test
    void transferMoney_shouldFail_whenSourceAccountDoesNotExist() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        String nonExistingAccountNumber = "99" + UUID.randomUUID().toString().replace("-", "").substring(0, 10);

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(nonExistingAccountNumber, account.getAccountNumber());
        long transferCountBefore = countTransferTransactions();


        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isNotFound());

        Account updatedAccount = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("1000.00"), updatedAccount.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        long transferCount = transactions.stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .count();

        assertEquals(transferCountBefore, transferCount);
    }

    @Test
    void transferMoney_shouldFail_whenDestinationAccountIsInactive() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        accountRepository.saveAndFlush(account);

        Account receiverAccount = new Account();
        receiverAccount.setCustomer(account.getCustomer());
        receiverAccount.setAccountNumber("20" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        receiverAccount.setAccountType(AccountType.SAVINGS);
        receiverAccount.setBalance(new BigDecimal("500.00"));
        receiverAccount.setStatus(AccountStatus.FROZEN);
        receiverAccount.setCurrency("INR");

        Account savedReceiverAccount = accountRepository.saveAndFlush(receiverAccount);

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber(), savedReceiverAccount.getAccountNumber());
        long transferCountBefore = countTransferTransactions();


        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict());

        Account updatedSender = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("1000.00"), updatedSender.getBalance());

        Account updatedReceiver = accountRepository.findByAccountNumber(savedReceiverAccount.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("500.00"), updatedReceiver.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        long transferCount = transactions.stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .count();

        assertEquals(transferCountBefore, transferCount);
    }

    @Test
    void transferMoney_shouldFail_whenAccountsHaveDifferentCurrencies() throws Exception {
        account.setBalance(new BigDecimal("1000.00"));
        account.setCurrency("INR");
        accountRepository.saveAndFlush(account);

        Account receiverAccount = new Account();
        receiverAccount.setCustomer(account.getCustomer());
        receiverAccount.setAccountNumber("20" + UUID.randomUUID().toString().replace("-", "").substring(0, 10));
        receiverAccount.setAccountType(AccountType.SAVINGS);
        receiverAccount.setBalance(new BigDecimal("500.00"));
        receiverAccount.setStatus(AccountStatus.ACTIVE);
        receiverAccount.setCurrency("USD");

        Account savedReceiverAccount = accountRepository.saveAndFlush(receiverAccount);

        String requestBody = """
            {
                "fromAccountNumber": "%s",
                "toAccountNumber": "%s",
                "amount": 300.00,
                "transactionPin": "123456"
            }
            """.formatted(account.getAccountNumber(), savedReceiverAccount.getAccountNumber());
        long transferCountBefore = countTransferTransactions();


        mockMvc.perform(post("/api/v1/transactions/transfer")
                        .with(jwt().jwt(jwt -> jwt.subject(subject))
                                .authorities(new SimpleGrantedAuthority("ROLE_CUSTOMER")))
                        .header("Idempotency-Key", UUID.randomUUID().toString())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(requestBody))
                .andExpect(status().isConflict());

        Account updatedSender = accountRepository.findByAccountNumber(account.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("1000.00"), updatedSender.getBalance());

        Account updatedReceiver = accountRepository.findByAccountNumber(savedReceiverAccount.getAccountNumber()).orElseThrow();
        assertEquals(new BigDecimal("500.00"), updatedReceiver.getBalance());

        List<Transaction> transactions = transactionRepository.findAll();
        long transferCount = transactions.stream()
                .filter(t -> t.getTransactionType() == TransactionType.TRANSFER)
                .count();

        assertEquals(transferCountBefore, transferCount);
    }
}
