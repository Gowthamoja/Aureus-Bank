CREATE TABLE pending_registrations (
                                       id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                       email VARCHAR(255) NOT NULL UNIQUE,
                                       password_hash VARCHAR(255) NOT NULL,
                                       first_name VARCHAR(100) NOT NULL,
                                       last_name VARCHAR(100) NOT NULL,

                                       otp_hash VARCHAR(255) NOT NULL,
                                       attempts INT NOT NULL DEFAULT 0,
                                       expires_at TIMESTAMPTZ NOT NULL,
                                       resend_cooldown_until TIMESTAMPTZ NOT NULL,

                                       created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                       updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_pending_registrations_email
    ON pending_registrations(email);