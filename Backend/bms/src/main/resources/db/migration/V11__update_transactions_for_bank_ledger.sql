-- Add transaction type
ALTER TABLE transactions
    ADD COLUMN transaction_type VARCHAR(20);

-- Allow from_account to be null
ALTER TABLE transactions
    ALTER COLUMN from_account DROP NOT NULL;

-- Allow to_account to be null
ALTER TABLE transactions
    ALTER COLUMN to_account DROP NOT NULL;

-- Update existing transactions as transfers
UPDATE transactions
SET transaction_type = 'TRANSFER';

-- Make transaction type required
ALTER TABLE transactions
    ALTER COLUMN transaction_type SET NOT NULL;