-- Allow ledger entries to reference customer accounts optionally
ALTER TABLE ledger_entries
    ALTER COLUMN account_id DROP NOT NULL;

-- Add reference to bank ledger accounts
ALTER TABLE ledger_entries
    ADD COLUMN bank_ledger_account_id UUID
        REFERENCES bank_ledger_accounts(id)
            ON DELETE RESTRICT;

-- Each ledger entry must reference exactly one account:
-- either a customer account or a bank ledger account
ALTER TABLE ledger_entries
    ADD CONSTRAINT chk_ledger_entry_account_reference
        CHECK (
            (account_id IS NOT NULL AND bank_ledger_account_id IS NULL)
                OR
            (account_id IS NULL AND bank_ledger_account_id IS NOT NULL)
            );

-- Index for bank ledger account lookups
CREATE INDEX idx_ledger_entries_bank_ledger_account_id
    ON ledger_entries(bank_ledger_account_id);