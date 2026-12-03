CREATE TABLE transactions (
                              id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                              from_account UUID NOT NULL
                                  REFERENCES accounts(id) ON DELETE RESTRICT,

                              to_account UUID NOT NULL
                                  REFERENCES accounts(id) ON DELETE RESTRICT,

                              amount NUMERIC(19,2) NOT NULL
                                  CHECK (amount > 0),

                              status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                                  CHECK (status IN ('PENDING', 'COMPLETED', 'FAILED')),

                              created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                              CONSTRAINT chk_transaction_different_accounts
                                  CHECK (from_account <> to_account)
);

CREATE INDEX idx_transactions_from_account
    ON transactions(from_account);

CREATE INDEX idx_transactions_to_account
    ON transactions(to_account);

CREATE INDEX idx_transactions_created_at
    ON transactions(created_at);


CREATE TABLE ledger_entries (
                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                transaction_id UUID NOT NULL
                                    REFERENCES transactions(id) ON DELETE RESTRICT,

                                account_id UUID NOT NULL
                                    REFERENCES accounts(id) ON DELETE RESTRICT,

                                entry_type VARCHAR(10) NOT NULL
                                    CHECK (entry_type IN ('DEBIT', 'CREDIT')),

                                amount NUMERIC(19,2) NOT NULL
                                    CHECK (amount > 0),

                                created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_ledger_entries_transaction_id
    ON ledger_entries(transaction_id);

CREATE INDEX idx_ledger_entries_account_id
    ON ledger_entries(account_id);