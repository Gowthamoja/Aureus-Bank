CREATE TABLE audit_logs (
                            id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                            actor_user_id UUID
                                                    REFERENCES users(id) ON DELETE SET NULL,

                            actor_role VARCHAR(30),

                            action VARCHAR(100) NOT NULL,

                            entity_type VARCHAR(50) NOT NULL,

                            entity_id UUID,

                            description TEXT,

                            ip_address VARCHAR(45),

                            created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_audit_logs_actor_user_id
    ON audit_logs(actor_user_id);

CREATE INDEX idx_audit_logs_action
    ON audit_logs(action);

CREATE INDEX idx_audit_logs_entity
    ON audit_logs(entity_type, entity_id);

CREATE INDEX idx_audit_logs_created_at
    ON audit_logs(created_at);
