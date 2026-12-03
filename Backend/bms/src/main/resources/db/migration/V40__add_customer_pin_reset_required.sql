ALTER TABLE customers
    ADD COLUMN pin_reset_required BOOLEAN NOT NULL DEFAULT FALSE;

-- V39 introduced a temporary authorization timestamp, but the reset workflow
-- is intentionally persistent until the customer successfully sets a new PIN.
ALTER TABLE customers
DROP COLUMN IF EXISTS pin_reset_authorized_until;
