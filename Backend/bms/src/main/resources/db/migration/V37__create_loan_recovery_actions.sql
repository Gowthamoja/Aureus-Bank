CREATE TABLE loan_recovery_actions (
    id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
    loan_id UUID NOT NULL REFERENCES loans(id) ON DELETE RESTRICT,
    actor_user_id UUID NOT NULL REFERENCES users(id) ON DELETE RESTRICT,
    action_type VARCHAR(30) NOT NULL
        CHECK (action_type IN (
            'CONTACT_ATTEMPT',
            'PROMISE_TO_PAY',
            'FOLLOW_UP',
            'ESCALATION',
            'NOTE',
            'DEFAULT_CONFIRMED'
        )),
    notes VARCHAR(2000) NOT NULL,
    promised_payment_date DATE,
    created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT chk_recovery_promise_date
        CHECK (
            (action_type = 'PROMISE_TO_PAY' AND promised_payment_date IS NOT NULL)
            OR (action_type <> 'PROMISE_TO_PAY' AND promised_payment_date IS NULL)
        )
);

CREATE INDEX idx_loan_recovery_actions_loan_created
    ON loan_recovery_actions (loan_id, created_at DESC);

CREATE INDEX idx_loan_schedule_due_status
    ON loan_repayment_schedule (status, due_date);
