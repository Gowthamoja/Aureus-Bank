CREATE TABLE loan_repayments (
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                 loan_id UUID NOT NULL
                                     REFERENCES loans(id),

                                 transaction_id UUID NOT NULL UNIQUE
                                     REFERENCES transactions(id),

                                 amount NUMERIC(19, 2) NOT NULL
                                     CHECK (amount > 0),

                                 principal_paid NUMERIC(19, 2) NOT NULL
                                     CHECK (principal_paid >= 0),

                                 interest_paid NUMERIC(19, 2) NOT NULL
                                     CHECK (interest_paid >= 0),

                                 outstanding_balance NUMERIC(19, 2) NOT NULL
                                     CHECK (outstanding_balance >= 0),

                                 repayment_date TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                 CONSTRAINT chk_repayment_amounts
                                     CHECK (amount = principal_paid + interest_paid)
);

CREATE INDEX idx_loan_repayments_loan_id
    ON loan_repayments(loan_id);