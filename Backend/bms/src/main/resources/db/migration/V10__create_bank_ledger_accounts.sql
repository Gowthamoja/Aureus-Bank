CREATE TABLE bank_ledger_accounts (
                                      id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                      account_code VARCHAR(50) NOT NULL UNIQUE,

                                      account_name VARCHAR(100) NOT NULL
);

INSERT INTO bank_ledger_accounts (account_code, account_name)
VALUES ('CASH_IN_HAND', 'Bank Cash Account');