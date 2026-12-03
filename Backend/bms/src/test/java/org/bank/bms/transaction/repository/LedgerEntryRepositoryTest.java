
package org.bank.bms.transaction.repository;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.account.repository.AccountRepository;
import org.bank.bms.transaction.entity.LedgerEntry;
import org.bank.bms.transaction.entity.LedgerEntryType;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.TransactionStatus;
import org.bank.bms.transaction.entity.TransactionType;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class LedgerEntryRepositoryTest {

    @Autowired
    private LedgerEntryRepository ledgerEntryRepository;

    @Autowired
    private TransactionRepository transactionRepository;

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private UserRepository userRepository;

    private Transaction transaction;
    private Account account;

    @BeforeEach
    void setUp() {

        String uniqueId = UUID.randomUUID().toString();

        User user = new User();
        user.setEmail("ledger-" + uniqueId + "@example.com");
        user.setKeycloakSubject("ledger-" + uniqueId);
        user.setStatus("ACTIVE");
        user.setRole("CUSTOMER");

        user = userRepository.save(user);

        Customer customer = new Customer();
        customer.setUser(user);
        customer.setFirstName("Ledger");
        customer.setLastName("Test");

        customer = customerRepository.save(customer);

        account = new Account();
        account.setCustomer(customer);
        account.setAccountNumber("LEDGER" + uniqueId.substring(0, 10));
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(new BigDecimal("1000.00"));
        account.setStatus(AccountStatus.ACTIVE);
        account.setCurrency("INR");

        account = accountRepository.save(account);

        transaction = new Transaction();
        transaction.setTransactionType(TransactionType.DEPOSIT);
        transaction.setToAccount(account);
        transaction.setAmount(new BigDecimal("500.00"));
        transaction.setStatus(TransactionStatus.COMPLETED);

        transaction = transactionRepository.save(transaction);
    }

    @Test
    void shouldFindLedgerEntriesByTransactionId() {

        LedgerEntry entry = new LedgerEntry();
        entry.setTransaction(transaction);
        entry.setAccount(account);
        entry.setEntryType(LedgerEntryType.CREDIT);
        entry.setAmount(new BigDecimal("500.00"));

        ledgerEntryRepository.save(entry);

        List<LedgerEntry> result =
                ledgerEntryRepository.findByTransactionId(transaction.getId());

        assertEquals(1, result.size());
        assertEquals(
                transaction.getId(),
                result.get(0).getTransaction().getId()
        );
        assertEquals(
                0,
                new BigDecimal("500.00").compareTo(result.get(0).getAmount())
        );
    }

    @Test
    void shouldFindLedgerEntriesByAccountId() {

        LedgerEntry entry = new LedgerEntry();
        entry.setTransaction(transaction);
        entry.setAccount(account);
        entry.setEntryType(LedgerEntryType.CREDIT);
        entry.setAmount(new BigDecimal("500.00"));

        ledgerEntryRepository.save(entry);

        List<LedgerEntry> result =
                ledgerEntryRepository.findByAccountId(account.getId());

        assertEquals(1, result.size());
        assertEquals(
                account.getId(),
                result.get(0).getAccount().getId()
        );
        assertEquals(
                0,
                new BigDecimal("500.00").compareTo(result.get(0).getAmount())
        );
    }

    @Test
    void shouldReturnEmptyListWhenNoLedgerEntriesExist() {

        List<LedgerEntry> result =
                ledgerEntryRepository.findByTransactionId(UUID.randomUUID());

        assertTrue(result.isEmpty());
    }
}
