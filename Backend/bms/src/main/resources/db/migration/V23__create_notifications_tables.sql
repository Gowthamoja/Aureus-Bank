CREATE TABLE notifications (
                               id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                               user_id UUID NOT NULL
                                   REFERENCES users(id) ON DELETE CASCADE,

                               title VARCHAR(150) NOT NULL,

                               message TEXT NOT NULL,

                               notification_type VARCHAR(30) NOT NULL
                                   CHECK (
                                       notification_type IN (
                                                             'ACCOUNT',
                                                             'TRANSACTION',
                                                             'LOAN',
                                                             'KYC',
                                                             'GENERAL'
                                           )
                                       ),

                               created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                               read_at TIMESTAMPTZ
);

CREATE INDEX idx_notifications_user_id
    ON notifications(user_id);

CREATE INDEX idx_notifications_created_at
    ON notifications(created_at);


CREATE TABLE notification_deliveries (
                                         id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                         notification_id UUID NOT NULL
                                             REFERENCES notifications(id) ON DELETE CASCADE,

                                         channel VARCHAR(20) NOT NULL
                                             CHECK (channel IN ('EMAIL', 'SMS')),

                                         status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                                             CHECK (status IN ('PENDING', 'SENT', 'FAILED')),

                                         recipient VARCHAR(255) NOT NULL,

                                         failure_reason TEXT,

                                         created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                         sent_at TIMESTAMPTZ,

                                         CONSTRAINT uk_notification_delivery_channel
                                             UNIQUE (notification_id, channel)
);

CREATE INDEX idx_notification_deliveries_status
    ON notification_deliveries(status);

CREATE INDEX idx_notification_deliveries_notification_id
    ON notification_deliveries(notification_id);
