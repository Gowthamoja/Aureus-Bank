-- Allow loan repayments to use the existing idempotency mechanism.

ALTER TABLE idempotency_records
DROP CONSTRAINT IF EXISTS idempotency_records_operation_type_check;

ALTER TABLE idempotency_records
    ADD CONSTRAINT idempotency_records_operation_type_check
        CHECK (
            operation_type IN (
                               'DEPOSIT',
                               'TRANSFER',
                               'WITHDRAWAL',
                               'LOAN_REPAYMENT'
                )
            );
