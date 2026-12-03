package org.bank.bms.fraud.repository;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.repository.TransactionRepository;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class FraudTransactionRepositoryTest {

    @Autowired private TransactionRepository transactionRepository;
    @Autowired private AccountRepository accountRepository;
    @Autowired private CustomerRepository customerRepository;
    @Autowired private UserRepository userRepository;

    private Account firstAccount;
    private Account secondAccount;

    @BeforeEach
    void setUp() {
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, 12);

        User user = new User();
        user.setKeycloakSubject("fraud-repository-" + suffix);
        user.setEmail("fraud-repository-" + suffix + "@example.com");
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        user = userRepository.saveAndFlush(user);

        Customer customer = new Customer();
        customer.setUser(user);
        customer.setFirstName("Fraud");
        customer.setLastName("Repository");
        customer = customerRepository.saveAndFlush(customer);

        firstAccount = account("FRD" + suffix + "A", customer);
        secondAccount = account("FRD" + suffix + "B", customer);
        firstAccount = accountRepository.saveAndFlush(firstAccount);
        secondAccount = accountRepository.saveAndFlush(secondAccount);
    }

    @Test
    void searchFraudRegister_shouldReturnDefaultFraudOutcomesWhenSearchIsBlank() {
        Transaction held = transaction(TransactionType.TRANSFER);
        held.setStatus(TransactionStatus.PENDING);
        held.setFraudStatus(FraudStatus.HOLD);
        held.setFraudScore(75);
        held.setFromAccount(firstAccount);
        held.setToAccount(secondAccount);
        transactionRepository.saveAndFlush(held);

        Page<Transaction> result = transactionRepository.searchFraudRegister(
                null, null, null, null, null, null, null,
                null, null, "", PageRequest.of(0, 10)
        );

        assertThat(result.getContent()).extracting(Transaction::getId)
                .contains(held.getId());
    }

    @Test
    void searchFraudRegister_shouldMatchAccountNumbersWithoutCaseSensitivity() {
        Transaction held = transaction(TransactionType.TRANSFER);
        held.setStatus(TransactionStatus.PENDING);
        held.setFraudStatus(FraudStatus.HOLD);
        held.setFraudScore(75);
        held.setFromAccount(firstAccount);
        held.setToAccount(secondAccount);
        transactionRepository.saveAndFlush(held);

        Page<Transaction> result = transactionRepository.searchFraudRegister(
                null, null, null, null, null, null, null,
                null, null, firstAccount.getAccountNumber().toLowerCase(),
                PageRequest.of(0, 10)
        );

        assertThat(result.getContent()).extracting(Transaction::getId)
                .contains(held.getId());
    }

    @Test
    void countRecentTransactionsByAccountId_shouldCountIncomingAndOutgoingTransactions() {
        Transaction outgoing = transaction(TransactionType.TRANSFER);
        outgoing.setCompletedAt(OffsetDateTime.now());
        outgoing.setFromAccount(firstAccount);
        outgoing.setToAccount(secondAccount);
        transactionRepository.saveAndFlush(outgoing);

        Transaction incoming = transaction(TransactionType.DEPOSIT);
        incoming.setCompletedAt(OffsetDateTime.now());
        incoming.setToAccount(firstAccount);
        transactionRepository.saveAndFlush(incoming);

        OffsetDateTime since = OffsetDateTime.now().minusMinutes(10);
        long count = transactionRepository.countRecentTransactionsByAccountId(firstAccount.getId(), since);

        assertThat(count).isEqualTo(2);
    }

    @Test
    void countRecentTransactionsByAccountId_shouldExcludeFailedTransactions() {
        Transaction failed = transaction(TransactionType.TRANSFER);
        failed.setStatus(TransactionStatus.FAILED);
        failed.setFromAccount(firstAccount);
        failed.setToAccount(secondAccount);
        failed.setCreatedAt(OffsetDateTime.now());
        transactionRepository.saveAndFlush(failed);

        long count = transactionRepository.countRecentTransactionsByAccountId(
                firstAccount.getId(), OffsetDateTime.now().minusMinutes(10)
        );

        assertThat(count).isZero();
    }

    @Test
    void countRecentTransactionsByAccountId_shouldReturnZeroWhenAccountHasNoTransactions() {
        long count = transactionRepository.countRecentTransactionsByAccountId(
                firstAccount.getId(), OffsetDateTime.now().minusMinutes(10)
        );

        assertThat(count).isZero();
    }

    private Account account(String number, Customer customer) {
        Account account = new Account();
        account.setCustomer(customer);
        account.setAccountNumber(number);
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(new BigDecimal("10000.00"));
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");
        return account;
    }

    private Transaction transaction(TransactionType type) {
        Transaction transaction = new Transaction();
        transaction.setTransactionType(type);
        transaction.setAmount(new BigDecimal("100.00"));
        transaction.setStatus(TransactionStatus.COMPLETED);
        return transaction;
    }
}
