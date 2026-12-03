CREATE TABLE compliance_alerts (

                                   id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                   customer_id UUID NOT NULL
                                       REFERENCES customers(id) ON DELETE RESTRICT,

                                   triggering_transaction_id UUID NOT NULL
                                       REFERENCES transactions(id) ON DELETE RESTRICT,

                                   alert_type VARCHAR(50) NOT NULL
                                       CHECK (
                                           alert_type IN (
                                                          'HIGH_CUMULATIVE_ACTIVITY',
                                                          'HIGH_TRANSACTION_FREQUENCY',
                                                          'RAPID_IN_OUT_MOVEMENT'
                                               )
                                           ),

                                   description TEXT NOT NULL,

                                   status VARCHAR(30) NOT NULL DEFAULT 'OPEN'
                                       CHECK (
                                           status IN (
                                                      'OPEN',
                                                      'UNDER_INVESTIGATION',
                                                      'ESCALATED',
                                                      'REPORTING',
                                                      'STR_SUBMITTED',
                                                      'CLOSED',
                                                      'DISMISSED'
                                               )
                                           ),

                                   investigation_notes TEXT,

                                   reviewed_by_user_id UUID
                                       REFERENCES users(id) ON DELETE SET NULL,

                                   reviewed_at TIMESTAMPTZ,

                                   created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                   updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                   CONSTRAINT uk_compliance_alert_customer_tx_type
                                       UNIQUE (
                                               customer_id,
                                               triggering_transaction_id,
                                               alert_type
                                           )
);

CREATE INDEX idx_compliance_alerts_customer
    ON compliance_alerts(customer_id);

CREATE INDEX idx_compliance_alerts_status
    ON compliance_alerts(status);

CREATE INDEX idx_compliance_alerts_created_at
    ON compliance_alerts(created_at);
