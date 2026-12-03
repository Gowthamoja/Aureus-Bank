CREATE TABLE principal_officer_reviews (

                                           id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                           compliance_alert_id UUID NOT NULL,

                                           principal_officer_user_id UUID NOT NULL,

                                           decision VARCHAR(30) NOT NULL,

                                           decision_notes VARCHAR(2000) NOT NULL,

                                           reviewed_at TIMESTAMPTZ NOT NULL,

                                           created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                           CONSTRAINT uk_principal_review_alert
                                               UNIQUE (compliance_alert_id),

                                           CONSTRAINT fk_principal_review_compliance_alert
                                               FOREIGN KEY (compliance_alert_id)
                                                   REFERENCES compliance_alerts(id)
                                                   ON DELETE RESTRICT,

                                           CONSTRAINT fk_principal_review_user
                                               FOREIGN KEY (principal_officer_user_id)
                                                   REFERENCES users(id)
                                                   ON DELETE RESTRICT,

                                           CONSTRAINT chk_principal_review_decision
                                               CHECK (decision IN ('STR_REQUIRED', 'NO_STR_REQUIRED'))
);


-- STR REPORTS

CREATE TABLE str_reports (

                             id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                             principal_officer_review_id UUID NOT NULL,

                             report_reference VARCHAR(50) NOT NULL,

                             report_details TEXT NOT NULL,

                             status VARCHAR(20) NOT NULL DEFAULT 'DRAFT',

                             prepared_by_user_id UUID NOT NULL,

                             prepared_at TIMESTAMPTZ,

                             submitted_at TIMESTAMPTZ,

                             created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                             updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                             CONSTRAINT uk_str_report_review
                                 UNIQUE (principal_officer_review_id),

                             CONSTRAINT uk_str_report_reference
                                 UNIQUE (report_reference),

                             CONSTRAINT fk_str_report_principal_review
                                 FOREIGN KEY (principal_officer_review_id)
                                     REFERENCES principal_officer_reviews(id)
                                     ON DELETE RESTRICT,

                             CONSTRAINT fk_str_report_prepared_by
                                 FOREIGN KEY (prepared_by_user_id)
                                     REFERENCES users(id)
                                     ON DELETE RESTRICT,

                             CONSTRAINT chk_str_report_status
                                 CHECK (status IN ('DRAFT', 'PREPARED', 'SUBMITTED'))
);


-- INDEXES

CREATE INDEX idx_principal_review_user
    ON principal_officer_reviews(principal_officer_user_id);

CREATE INDEX idx_principal_review_decision
    ON principal_officer_reviews(decision);

CREATE INDEX idx_principal_review_created_at
    ON principal_officer_reviews(created_at DESC);

CREATE INDEX idx_str_report_status
    ON str_reports(status);

CREATE INDEX idx_str_report_prepared_by
    ON str_reports(prepared_by_user_id);

CREATE INDEX idx_str_report_created_at
    ON str_reports(created_at DESC);
