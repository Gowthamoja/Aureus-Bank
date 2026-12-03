
CREATE TABLE accounts (
                          id UUID PRIMARY KEY,

                          customer_id UUID NOT NULL,
                          account_number VARCHAR(20) NOT NULL,
                          account_type VARCHAR(20) NOT NULL,

                          balance NUMERIC(19, 2) NOT NULL DEFAULT 0.00,
                          status VARCHAR(20) NOT NULL DEFAULT 'PENDING',
                          currency VARCHAR(3) NOT NULL DEFAULT 'INR',

                          version BIGINT NOT NULL DEFAULT 0,

                          created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                          updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                          CONSTRAINT uk_accounts_account_number
                              UNIQUE (account_number),

                          CONSTRAINT fk_accounts_customer
                              FOREIGN KEY (customer_id)
                                  REFERENCES customers(id)
                                  ON DELETE RESTRICT,

                          CONSTRAINT chk_accounts_account_type
                              CHECK (account_type IN ('SAVINGS', 'CURRENT')),

                          CONSTRAINT chk_accounts_status
                              CHECK (status IN ('PENDING', 'ACTIVE', 'FROZEN', 'CLOSED')),

                          CONSTRAINT chk_accounts_balance
                              CHECK (balance >= 0),

                          CONSTRAINT chk_accounts_account_number
                              CHECK (length(trim(account_number)) > 0),

                          CONSTRAINT chk_accounts_currency
                              CHECK (length(currency) = 3)
);

CREATE INDEX idx_accounts_customer_id
    ON accounts(customer_id);
