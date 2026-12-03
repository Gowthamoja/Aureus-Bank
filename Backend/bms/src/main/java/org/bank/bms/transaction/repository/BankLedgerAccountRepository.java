package org.bank.bms.transaction.repository;

import org.bank.bms.transaction.entity.BankLedgerAccount;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;

public interface BankLedgerAccountRepository
        extends JpaRepository<BankLedgerAccount, UUID> {

    Optional<BankLedgerAccount> findByAccountCode(String accountCode);
}