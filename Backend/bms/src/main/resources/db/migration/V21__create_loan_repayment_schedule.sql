CREATE TABLE loan_repayment_schedule (
                                         id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                         loan_id UUID NOT NULL REFERENCES loans(id),

                                         emi_number INTEGER NOT NULL,

                                         due_date DATE NOT NULL,

                                         scheduled_emi NUMERIC(19, 2) NOT NULL,

                                         principal_due NUMERIC(19, 2) NOT NULL,

                                         interest_due NUMERIC(19, 2) NOT NULL,

                                         status VARCHAR(20) NOT NULL DEFAULT 'PENDING',

                                         paid_at TIMESTAMPTZ,

                                         created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                         CONSTRAINT uk_loan_emi_number
                                             UNIQUE (loan_id, emi_number),

                                         CONSTRAINT chk_schedule_status
                                             CHECK (status IN ('PENDING', 'PAID', 'OVERDUE')),

                                         CONSTRAINT chk_emi_number
                                             CHECK (emi_number > 0)
);