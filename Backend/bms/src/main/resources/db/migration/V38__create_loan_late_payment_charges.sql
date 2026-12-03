-- A single percentage-based late charge may be assessed for each overdue EMI.
-- The unique schedule constraint makes assessment idempotent.
CREATE TABLE loan_late_payment_charges (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    loan_id UUID NOT NULL REFERENCES loans(id) ON DELETE RESTRICT,
    repayment_schedule_id UUID NOT NULL UNIQUE
        REFERENCES loan_repayment_schedule(id) ON DELETE RESTRICT,
    charge_percentage NUMERIC(5,2) NOT NULL
        CHECK (charge_percentage > 0 AND charge_percentage <= 100),
    amount NUMERIC(19,2) NOT NULL CHECK (amount > 0),
    status VARCHAR(20) NOT NULL DEFAULT 'OUTSTANDING'
        CHECK (status IN ('OUTSTANDING', 'PAID')),
    assessed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    paid_at TIMESTAMPTZ,
    transaction_id UUID UNIQUE REFERENCES transactions(id) ON DELETE RESTRICT,
    CONSTRAINT chk_late_charge_paid_state CHECK (
        (status = 'OUTSTANDING' AND paid_at IS NULL AND transaction_id IS NULL)
        OR
        (status = 'PAID' AND paid_at IS NOT NULL AND transaction_id IS NOT NULL)
    )
);

CREATE INDEX idx_loan_late_payment_charges_loan_status
    ON loan_late_payment_charges(loan_id, status);

INSERT INTO bank_ledger_accounts (account_code, account_name)
VALUES ('LATE_FEE_INCOME', 'Bank Late Payment Fee Income');

ALTER TABLE loan_repayments
    ADD COLUMN late_fee_paid NUMERIC(19,2) NOT NULL DEFAULT 0
        CHECK (late_fee_paid >= 0);

-- The repayment amount now includes principal, interest, and the late fee.
ALTER TABLE loan_repayments
    DROP CONSTRAINT chk_repayment_amounts;

ALTER TABLE loan_repayments
    ADD CONSTRAINT chk_repayment_amounts
        CHECK (amount = principal_paid + interest_paid + late_fee_paid);
