CREATE TABLE loans (
                       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                       customer_id UUID NOT NULL
                           REFERENCES customers(id) ON DELETE RESTRICT,

                       disbursement_account_id UUID NOT NULL
                           REFERENCES accounts(id) ON DELETE RESTRICT,

                       loan_type VARCHAR(20) NOT NULL
                           CHECK (loan_type IN ('PERSONAL', 'HOME', 'VEHICLE', 'BUSINESS')),

                       requested_amount NUMERIC(19, 2) NOT NULL
                           CHECK (requested_amount > 0),

                       approved_amount NUMERIC(19, 2)
                           CHECK (approved_amount IS NULL OR approved_amount > 0),

                       annual_interest_rate NUMERIC(5, 2)
                           CHECK (annual_interest_rate IS NULL OR annual_interest_rate >= 0),

                       tenure_months INTEGER NOT NULL
                           CHECK (tenure_months > 0),

                       emi_amount NUMERIC(19, 2)
                           CHECK (emi_amount IS NULL OR emi_amount > 0),

                       outstanding_amount NUMERIC(19, 2)
                           CHECK (outstanding_amount IS NULL OR outstanding_amount >= 0),

                       status VARCHAR(20) NOT NULL DEFAULT 'APPLIED'
                           CHECK (
                               status IN (
                                          'APPLIED',
                                          'UNDER_REVIEW',
                                          'APPROVED',
                                          'REJECTED',
                                          'DISBURSED',
                                          'ACTIVE',
                                          'CLOSED',
                                          'DEFAULTED'
                                   )
                               ),

                       purpose VARCHAR(500),

                       rejection_reason VARCHAR(500),

                       applied_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                       reviewed_at TIMESTAMPTZ,

                       disbursed_at TIMESTAMPTZ,

                       created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                       updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                       version BIGINT NOT NULL DEFAULT 0
);

CREATE INDEX idx_loans_customer_id
    ON loans(customer_id);

CREATE INDEX idx_loans_disbursement_account_id
    ON loans(disbursement_account_id);

CREATE INDEX idx_loans_status
    ON loans(status);