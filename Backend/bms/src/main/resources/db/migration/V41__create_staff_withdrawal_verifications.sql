CREATE TABLE staff_withdrawal_verifications (
                                                id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                                transaction_id UUID NOT NULL UNIQUE
                                                    REFERENCES transactions(id) ON DELETE RESTRICT,
                                                employee_id UUID NOT NULL
                                                    REFERENCES employees(id) ON DELETE RESTRICT,
                                                verification_method VARCHAR(40) NOT NULL,
                                                identity_verified BOOLEAN NOT NULL DEFAULT TRUE,
                                                verification_reference VARCHAR(100),
                                                verification_notes VARCHAR(500) NOT NULL,
                                                verified_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                                ip_address VARCHAR(45)
);

CREATE INDEX idx_staff_withdrawal_verifications_employee
    ON staff_withdrawal_verifications(employee_id);

CREATE INDEX idx_staff_withdrawal_verifications_verified_at
    ON staff_withdrawal_verifications(verified_at);
