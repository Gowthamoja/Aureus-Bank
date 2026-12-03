package org.bank.bms.transaction.entity;

import org.bank.bms.account.entity.Account;
import org.bank.bms.transaction.entity.Transaction;
import org.bank.bms.transaction.entity.LedgerEntryType;
import org.bank.bms.transaction.entity.BankLedgerAccount;

import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.hibernate.annotations.CreationTimestamp;

import java.math.BigDecimal;
import java.time.OffsetDateTime;
import java.util.UUID;

@Entity
@Table(name = "ledger_entries")
@Getter
@Setter
@NoArgsConstructor
public class LedgerEntry {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    private UUID id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "transaction_id", nullable = false)
    private Transaction transaction;

    // Customer account (used for transfers, deposits, withdrawals, etc.)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "account_id")
    private Account account;

    // Bank ledger account (used for cash, loan receivables, interest income, etc.)
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "bank_ledger_account_id")
    private BankLedgerAccount bankLedgerAccount;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 10)
    private LedgerEntryType entryType;

    @Column(nullable = false, precision = 19, scale = 2)
    private BigDecimal amount;

    @CreationTimestamp
    @Column(name = "created_at", nullable = false, updatable = false)
    private OffsetDateTime createdAt;
}