CREATE TABLE aml_event_outbox (
                                  id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                  transaction_id UUID NOT NULL,

                                  status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                                      CHECK (status IN ('PENDING', 'RETRY', 'PROCESSED', 'FAILED')),

                                  attempt_count INTEGER NOT NULL DEFAULT 0
                                      CHECK (attempt_count >= 0),

                                  next_attempt_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                  last_error TEXT,

                                  created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                  processed_at TIMESTAMPTZ,

                                  CONSTRAINT uk_aml_outbox_transaction
                                      UNIQUE (transaction_id),

                                  CONSTRAINT fk_aml_outbox_transaction
                                      FOREIGN KEY (transaction_id)
                                          REFERENCES transactions(id)
                                          ON DELETE RESTRICT
);

CREATE INDEX idx_aml_outbox_due_events
    ON aml_event_outbox(status, next_attempt_at, created_at);
