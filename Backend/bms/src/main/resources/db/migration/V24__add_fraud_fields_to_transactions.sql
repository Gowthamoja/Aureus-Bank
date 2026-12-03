-- Migration to add fraud detection columns to transactions table
ALTER TABLE transactions
    ADD COLUMN fraud_score INTEGER,
    ADD COLUMN fraud_status VARCHAR(20);