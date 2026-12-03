-- Migration V25: Add PENDING_APPROVAL and FAILED to idempotency_records status check
ALTER TABLE idempotency_records
DROP CONSTRAINT IF EXISTS idempotency_records_status_check;

ALTER TABLE idempotency_records
    ADD CONSTRAINT idempotency_records_status_check
        CHECK (status IN ('PROCESSING', 'PENDING_APPROVAL', 'COMPLETED', 'FAILED'));