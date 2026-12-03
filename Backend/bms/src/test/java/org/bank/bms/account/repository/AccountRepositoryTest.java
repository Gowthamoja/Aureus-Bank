
package org.bank.bms.account.repository;

import org.bank.bms.account.entity.Account;
import org.bank.bms.account.entity.AccountStatus;
import org.bank.bms.account.entity.AccountType;
import org.bank.bms.user.entity.Customer;
import org.bank.bms.user.entity.User;
import org.bank.bms.user.repository.CustomerRepository;
import org.bank.bms.user.repository.UserRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;

import java.math.BigDecimal;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class AccountRepositoryTest {

    @Autowired
    private AccountRepository accountRepository;

    @Autowired
    private CustomerRepository customerRepository;

    @Autowired
    private UserRepository userRepository;

    private Customer customer;

    @BeforeEach
    void setUp() {
        User user = new User(
                "test-subject",
                "test@example.com"
        );

        user = userRepository.saveAndFlush(user);

        customer = new Customer(
                user,
                "Test",
                "Customer",
                null,
                "9876543210",
                "Test Street",
                "Hyderabad",
                "500001"
        );

        customer = customerRepository.saveAndFlush(customer);
    }

    private Account createAccount(
            String accountNumber,
            AccountStatus status
    ) {
        Account account = new Account();

        account.setCustomer(customer);
        account.setAccountNumber(accountNumber);
        account.setAccountType(AccountType.SAVINGS);
        account.setBalance(BigDecimal.ZERO);
        account.setStatus(status);
        account.setCurrency("INR");

        return account;
    }

    @Test
    void shouldSaveAndFindAccountById() {
        Account saved = accountRepository.saveAndFlush(
                createAccount("100000000001", AccountStatus.ACTIVE)
        );

        Optional<Account> result = accountRepository.findById(saved.getId());

        assertTrue(result.isPresent());
        assertEquals("100000000001", result.get().getAccountNumber());
    }

    @Test
    void shouldFindAccountsByCustomerId() {
        accountRepository.saveAndFlush(
                createAccount("100000000002", AccountStatus.ACTIVE)
        );

        accountRepository.saveAndFlush(
                createAccount("100000000003", AccountStatus.PENDING)
        );

        List<Account> result =
                accountRepository.findByCustomerId(customer.getId());

        assertEquals(2, result.size());

        assertTrue(result.stream().allMatch(
                account -> account.getCustomer().getId().equals(customer.getId())
        ));
    }

    @Test
    void shouldFindAccountByAccountNumber() {
        accountRepository.saveAndFlush(
                createAccount("100000000004", AccountStatus.ACTIVE)
        );

        Optional<Account> result =
                accountRepository.findByAccountNumber("100000000004");

        assertTrue(result.isPresent());
        assertEquals("100000000004", result.get().getAccountNumber());
    }

    @Test
    void shouldReturnWhetherAccountNumberExists() {
        accountRepository.saveAndFlush(
                createAccount("100000000005", AccountStatus.ACTIVE)
        );

        assertTrue(accountRepository.existsByAccountNumber("100000000005"));
        assertFalse(accountRepository.existsByAccountNumber("199999999999"));
    }

    @Test
    void shouldCountAccountsByStatus() {

        long activeCountBefore =
                accountRepository.countByStatus(AccountStatus.ACTIVE);

        long pendingCountBefore =
                accountRepository.countByStatus(AccountStatus.PENDING);

        accountRepository.saveAndFlush(
                createAccount("100000000006", AccountStatus.ACTIVE)
        );

        accountRepository.saveAndFlush(
                createAccount("100000000007", AccountStatus.ACTIVE)
        );

        accountRepository.saveAndFlush(
                createAccount("100000000008", AccountStatus.PENDING)
        );

        assertEquals(
                activeCountBefore + 2,
                accountRepository.countByStatus(AccountStatus.ACTIVE)
        );

        assertEquals(
                pendingCountBefore + 1,
                accountRepository.countByStatus(AccountStatus.PENDING)
        );
    }

    @Test
    void shouldFindAccountByAccountNumberForUpdate() {
        accountRepository.saveAndFlush(
                createAccount("100000000009", AccountStatus.ACTIVE)
        );

        Optional<Account> result = accountRepository
                .findByAccountNumberForUpdate("100000000009");

        assertTrue(result.isPresent());
        assertEquals("100000000009", result.get().getAccountNumber());
    }

    @Test
    void shouldFindAccountByIdForUpdate() {
        Account saved = accountRepository.saveAndFlush(
                createAccount("100000000010", AccountStatus.ACTIVE)
        );

        Optional<Account> result =
                accountRepository.findByIdForUpdate(saved.getId());

        assertTrue(result.isPresent());
        assertEquals(saved.getId(), result.get().getId());
    }
}
