CREATE TABLE idempotency_records (
                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                     user_id UUID NOT NULL
                                         REFERENCES users(id),

                                     idempotency_key VARCHAR(100) NOT NULL,

                                     operation_type VARCHAR(20) NOT NULL
                                         CHECK (
                                             operation_type IN (
                                                                'DEPOSIT',
                                                                'TRANSFER',
                                                                'WITHDRAWAL'
                                                 )
                                             ),

                                     request_hash VARCHAR(64) NOT NULL,

                                     transaction_id UUID
                                         REFERENCES transactions(id),

                                     response_body TEXT,

                                     status VARCHAR(20) NOT NULL DEFAULT 'PROCESSING'
                                         CHECK (
                                             status IN (
                                                        'PROCESSING',
                                                        'COMPLETED'
                                                 )
                                             ),

                                     created_at TIMESTAMPTZ NOT NULL
                                         DEFAULT CURRENT_TIMESTAMP,

                                     updated_at TIMESTAMPTZ NOT NULL
                                         DEFAULT CURRENT_TIMESTAMP,

                                     CONSTRAINT uk_idempotency_user_operation_key
                                         UNIQUE (
                                                 user_id,
                                                 operation_type,
                                                 idempotency_key
                                             )
);

CREATE INDEX idx_idempotency_transaction_id
    ON idempotency_records(transaction_id);

CREATE INDEX idx_idempotency_created_at
    ON idempotency_records(created_at);