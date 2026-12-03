
package org.bank.bms.transaction.repository;

import jakarta.persistence.EntityManager;
import jakarta.persistence.PersistenceContext;
import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.fraud.entity.FraudStatus;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class TransactionRepositoryTest {

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private UserRepository userRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private AccountRepository accountRepository;

    @PersistenceContext
    private EntityManager entityManager;

    @Test
    void shouldSaveAndFindTransactionById() {

        Transaction transaction = new Transaction();

        transaction.setTransactionType(TransactionType.DEPOSIT);
        transaction.setAmount(new BigDecimal("1000.00"));
        transaction.setStatus(TransactionStatus.COMPLETED);

        Transaction savedTransaction =
                transactionRepository.save(transaction);

        var foundTransaction =
                transactionRepository.findById(savedTransaction.getId());

        assertThat(foundTransaction).isPresent();
        assertThat(foundTransaction.get().getTransactionType())
                .isEqualTo(TransactionType.DEPOSIT);
        assertThat(foundTransaction.get().getAmount())
                .isEqualByComparingTo("1000.00");
        assertThat(foundTransaction.get().getStatus())
                .isEqualTo(TransactionStatus.COMPLETED);
    }

    @Test
    void shouldFetchSourceAccountHolderForFraudInvestigation() {
        String unique = UUID.randomUUID().toString();

        User user = new User(
                "fraud-investigation-" + unique,
                "fraud-investigation-" + unique + "@example.com"
        );
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        user = userRepository.saveAndFlush(user);

        Customer customer = new Customer();
        customer.setUser(user);
        customer.setFirstName("Investigation");
        customer.setLastName("Customer");
        customer.setPhone("+919876543210");
        customer = customerRepository.saveAndFlush(customer);

        Account sourceAccount = new Account();
        sourceAccount.setCustomer(customer);
        sourceAccount.setAccountNumber("9" + String.format(
                "%011d",
                Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 100_000_000_000L)
        ));
        sourceAccount.setAccountType(AccountType.SAVINGS);
        sourceAccount.setBalance(new BigDecimal("5000.00"));
        sourceAccount.setStatus(AccountStatus.ACTIVE);
        sourceAccount.setCurrency("INR");
        sourceAccount = accountRepository.saveAndFlush(sourceAccount);

        Transaction transaction = new Transaction();
        transaction.setTransactionType(TransactionType.TRANSFER);
        transaction.setFromAccount(sourceAccount);
        transaction.setAmount(new BigDecimal("750.00"));
        transaction.setStatus(TransactionStatus.PENDING);
        transaction.setFraudStatus(FraudStatus.HOLD);
        transaction = transactionRepository.saveAndFlush(transaction);

        UUID transactionId = transaction.getId();
        entityManager.clear();

        Transaction result = transactionRepository
                .findForFraudInvestigation(transactionId)
                .orElseThrow();

        assertThat(result.getFromAccount().getAccountNumber())
                .isEqualTo(sourceAccount.getAccountNumber());
        assertThat(result.getFromAccount().getCustomer().getFirstName())
                .isEqualTo("Investigation");
        assertThat(result.getFromAccount().getCustomer().getPhone())
                .isEqualTo("+919876543210");
        assertThat(result.getFromAccount().getCustomer().getUser().getEmail())
                .isEqualTo(user.getEmail());
    }

    @Test
    void shouldReturnEmptyWhenTransactionDoesNotExist() {

        var result = transactionRepository.findById(
                java.util.UUID.randomUUID()
        );

        assertThat(result).isEmpty();
    }

    @Test
    void shouldFindAllTransactions() {

        Transaction transaction1 = new Transaction();
        transaction1.setTransactionType(TransactionType.DEPOSIT);
        transaction1.setAmount(new BigDecimal("1000.00"));
        transaction1.setStatus(TransactionStatus.COMPLETED);

        Transaction transaction2 = new Transaction();
        transaction2.setTransactionType(TransactionType.WITHDRAWAL);
        transaction2.setAmount(new BigDecimal("500.00"));
        transaction2.setStatus(TransactionStatus.COMPLETED);

        Transaction savedTransaction1 =
                transactionRepository.save(transaction1);

        Transaction savedTransaction2 =
                transactionRepository.save(transaction2);

        var transactions = transactionRepository.findAll();

        assertThat(transactions)
                .extracting(Transaction::getId)
                .contains(
                        savedTransaction1.getId(),
                        savedTransaction2.getId()
                );
    }

    @Test
    void shouldDetectPendingOrHeldTransactionsForAccountClosure() {
        String unique = UUID.randomUUID().toString();

        User user = new User(
                "account-closure-" + unique,
                "account-closure-" + unique + "@example.com"
        );
        user.setRole("CUSTOMER");
        user.setStatus("ACTIVE");
        user = userRepository.saveAndFlush(user);

        Customer customer = new Customer();
        customer.setUser(user);
        customer.setFirstName("Closure");
        customer.setLastName("Customer");
        customer = customerRepository.saveAndFlush(customer);

        Account account = new Account();
        account.setCustomer(customer);
        account.setAccountNumber("8" + String.format(
                "%011d",
                Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 100_000_000_000L)
        ));
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");
        account = accountRepository.saveAndFlush(account);

        Transaction pending = new Transaction();
        pending.setTransactionType(TransactionType.WITHDRAWAL);
        pending.setFromAccount(account);
        pending.setAmount(new BigDecimal("100.00"));
        pending.setStatus(TransactionStatus.PENDING);
        pending.setFraudStatus(FraudStatus.HOLD);
        transactionRepository.saveAndFlush(pending);

        assertThat(transactionRepository.existsUnresolvedTransactionForAccount(account.getId()))
                .isTrue();

        Account incomingAccount = new Account();
        incomingAccount.setCustomer(customer);
        incomingAccount.setAccountNumber("7" + String.format(
                "%011d",
                Math.floorMod(UUID.randomUUID().getLeastSignificantBits(), 100_000_000_000L)
        ));
        incomingAccount.setAccountType(AccountType.SAVINGS);
        incomingAccount.setBalance(BigDecimal.ZERO);
        incomingAccount.setStatus(AccountStatus.ACTIVE);
        incomingAccount.setCurrency("INR");
        incomingAccount = accountRepository.saveAndFlush(incomingAccount);

        Transaction pendingDeposit = new Transaction();
        pendingDeposit.setTransactionType(TransactionType.DEPOSIT);
        pendingDeposit.setToAccount(incomingAccount);
        pendingDeposit.setAmount(new BigDecimal("50.00"));
        pendingDeposit.setStatus(TransactionStatus.PENDING);
        transactionRepository.saveAndFlush(pendingDeposit);

        assertThat(transactionRepository.existsUnresolvedTransactionForAccount(incomingAccount.getId()))
                .isTrue();

        // A rejected fraud hold retains its HOLD risk classification but has FAILED
        // transaction status, so it is resolved and must not block account closure.
        pendingDeposit.setStatus(TransactionStatus.FAILED);
        transactionRepository.saveAndFlush(pendingDeposit);

        assertThat(transactionRepository.existsUnresolvedTransactionForAccount(incomingAccount.getId()))
                .isFalse();
    }

}
