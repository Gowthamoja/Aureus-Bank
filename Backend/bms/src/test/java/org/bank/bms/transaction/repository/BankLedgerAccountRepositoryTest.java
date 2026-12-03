package org.bank.bms.transaction.repository;

import org.bank.bms.transaction.entity.BankLedgerAccount;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.jdbc.test.autoconfigure.AutoConfigureTestDatabase;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;

@DataJpaTest
@AutoConfigureTestDatabase(replace = AutoConfigureTestDatabase.Replace.NONE)
class BankLedgerAccountRepositoryTest {

    @Autowired
    private BankLedgerAccountRepository bankLedgerAccountRepository;

    @Test
    void shouldSaveAndFindBankLedgerAccountByAccountCode() {
        BankLedgerAccount account = new BankLedgerAccount();
        account.setAccountCode("CASH");
        account.setAccountName("Bank Cash Account");

        BankLedgerAccount saved =
                bankLedgerAccountRepository.save(account);

        Optional<BankLedgerAccount> result =
                bankLedgerAccountRepository.findByAccountCode("CASH");

        assertTrue(result.isPresent());
        assertEquals(saved.getId(), result.get().getId());
        assertEquals("CASH", result.get().getAccountCode());
        assertEquals("Bank Cash Account", result.get().getAccountName());
    }

    @Test
    void shouldReturnEmptyWhenAccountCodeDoesNotExist() {
        Optional<BankLedgerAccount> result =
                bankLedgerAccountRepository.findByAccountCode("NON_EXISTENT");

        assertTrue(result.isEmpty());
    }
}