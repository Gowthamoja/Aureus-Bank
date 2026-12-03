ALTER TABLE customers
    ADD COLUMN transaction_pin_hash VARCHAR(255),
    ADD COLUMN pin_failed_attempts INT NOT NULL DEFAULT 0,
    ADD COLUMN pin_locked_until TIMESTAMP WITH TIME ZONE;