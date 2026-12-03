ALTER TABLE transactions
    ADD COLUMN completed_at TIMESTAMPTZ;

-- Existing completed transactions predate this field. Their creation time
-- is the best available historical approximation.
UPDATE transactions
SET completed_at = created_at
WHERE status = 'COMPLETED'
  AND completed_at IS NULL;

CREATE INDEX idx_transactions_completed_at
    ON transactions(completed_at);
