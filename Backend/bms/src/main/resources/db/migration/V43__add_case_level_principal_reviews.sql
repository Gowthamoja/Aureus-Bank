-- Case-level Principal Officer decisions.
-- Existing alert-level reviews remain unchanged.

CREATE TABLE aml_case_principal_reviews (
                                            id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                            investigation_case_id UUID NOT NULL,

                                            principal_officer_user_id UUID NOT NULL,

                                            decision VARCHAR(30) NOT NULL,

                                            decision_notes VARCHAR(2000) NOT NULL,

                                            reviewed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                            CONSTRAINT uk_aml_case_principal_review_case
                                                UNIQUE (investigation_case_id),

                                            CONSTRAINT fk_aml_case_review_case
                                                FOREIGN KEY (investigation_case_id)
                                                    REFERENCES aml_investigation_cases(id)
                                                    ON DELETE RESTRICT,

                                            CONSTRAINT fk_aml_case_review_officer
                                                FOREIGN KEY (principal_officer_user_id)
                                                    REFERENCES users(id)
                                                    ON DELETE RESTRICT,

                                            CONSTRAINT chk_aml_case_review_decision
                                                CHECK (decision IN ('STR_REQUIRED', 'NO_STR_REQUIRED'))
);

CREATE INDEX idx_aml_case_principal_review_officer
    ON aml_case_principal_reviews(
                                  principal_officer_user_id,
                                  reviewed_at DESC
        );


-- Add case-level ownership to STR reports.
-- Existing alert-level references are retained.

ALTER TABLE str_reports
    ALTER COLUMN principal_officer_review_id DROP NOT NULL;

ALTER TABLE str_reports
    ADD COLUMN investigation_case_id UUID NULL
        REFERENCES aml_investigation_cases(id)
        ON DELETE RESTRICT;

ALTER TABLE str_reports
    ADD CONSTRAINT uk_str_report_case
        UNIQUE (investigation_case_id);

ALTER TABLE str_reports
    ADD CONSTRAINT chk_str_report_single_owner
        CHECK (
            num_nonnulls(
                    principal_officer_review_id,
                    investigation_case_id
            ) = 1
            );

CREATE INDEX idx_str_reports_investigation_case
    ON str_reports(investigation_case_id)
    WHERE investigation_case_id IS NOT NULL;
