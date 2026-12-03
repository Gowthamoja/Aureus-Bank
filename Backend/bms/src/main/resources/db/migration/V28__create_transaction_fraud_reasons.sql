CREATE TABLE transaction_fraud_reasons (
                                           transaction_id UUID NOT NULL,
                                           reason_order INTEGER NOT NULL,
                                           reason VARCHAR(500) NOT NULL,

                                           CONSTRAINT pk_transaction_fraud_reasons
                                               PRIMARY KEY (transaction_id, reason_order),

                                           CONSTRAINT fk_transaction_fraud_reasons_transaction
                                               FOREIGN KEY (transaction_id)
                                                   REFERENCES transactions(id)
                                                   ON DELETE CASCADE
);
