-- Persistent investigation cases.
-- Existing alert records and their notes remain intact.

CREATE TABLE aml_investigation_cases (
                                         id UUID PRIMARY KEY DEFAULT gen_random_uuid(),
                                         case_reference VARCHAR(40) NOT NULL UNIQUE,
                                         customer_id UUID NOT NULL
                                             REFERENCES customers(id) ON DELETE RESTRICT,
                                         status VARCHAR(35) NOT NULL DEFAULT 'OPEN',
                                         priority VARCHAR(20) NOT NULL DEFAULT 'MEDIUM',
                                         assigned_to_user_id UUID
                                             REFERENCES users(id) ON DELETE RESTRICT,
                                         opened_by_user_id UUID
                                             REFERENCES users(id) ON DELETE RESTRICT,
                                         version BIGINT NOT NULL DEFAULT 0,
                                         created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                         updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,
                                         closed_at TIMESTAMPTZ,

                                         CONSTRAINT chk_aml_case_status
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

                                         CONSTRAINT chk_aml_case_priority
                                             CHECK (
                                                 priority IN (
                                                              'LOW',
                                                              'MEDIUM',
                                                              'HIGH',
                                                              'CRITICAL'
                                                     )
                                                 )
);

CREATE INDEX idx_aml_cases_status_updated
    ON aml_investigation_cases(status, updated_at DESC);

CREATE INDEX idx_aml_cases_customer_created
    ON aml_investigation_cases(customer_id, created_at DESC);

CREATE INDEX idx_aml_cases_assignee_status
    ON aml_investigation_cases(assigned_to_user_id, status);

-- Link existing alerts to their new investigation cases.
ALTER TABLE compliance_alerts
    ADD COLUMN investigation_case_id UUID NULL
        REFERENCES aml_investigation_cases(id) ON DELETE RESTRICT;

CREATE INDEX idx_compliance_alerts_case
    ON compliance_alerts(investigation_case_id)
    WHERE investigation_case_id IS NOT NULL;

-- Consolidate active alerts for each customer into one case.
-- Terminal alerts are deliberately left untouched.

WITH active_customers AS (
    SELECT DISTINCT customer_id
    FROM compliance_alerts
    WHERE status IN (
                     'OPEN',
                     'UNDER_INVESTIGATION',
                     'ESCALATED',
                     'REPORTING'
        )
),
     created_cases AS (
INSERT INTO aml_investigation_cases (
    id,
    case_reference,
    customer_id,
    status,
    priority,
    created_at,
    updated_at
)
SELECT
    gen_random_uuid(),
    'AML-' || upper(
            substr(
                    replace(gen_random_uuid()::text, '-', ''),
                    1,
                    12
            )
              ),
    ac.customer_id,
    CASE
        WHEN bool_or(ca.status = 'REPORTING')
            THEN 'REPORTING'
        WHEN bool_or(ca.status = 'ESCALATED')
            THEN 'ESCALATED'
        WHEN bool_or(ca.status = 'UNDER_INVESTIGATION')
            THEN 'UNDER_INVESTIGATION'
        ELSE 'OPEN'
        END,
    CASE
        WHEN bool_or(
                ca.alert_type = 'RAPID_IN_OUT_MOVEMENT'
             ) THEN 'HIGH'
        WHEN bool_or(
                ca.alert_type = 'HIGH_CUMULATIVE_ACTIVITY'
             ) THEN 'HIGH'
        ELSE 'MEDIUM'
        END,
    min(ca.created_at),
    max(ca.updated_at)
FROM active_customers ac
         JOIN compliance_alerts ca
              ON ca.customer_id = ac.customer_id
WHERE ca.status IN (
                    'OPEN',
                    'UNDER_INVESTIGATION',
                    'ESCALATED',
                    'REPORTING'
    )
GROUP BY ac.customer_id
    RETURNING id, customer_id
)
UPDATE compliance_alerts ca
SET investigation_case_id = cc.id
    FROM created_cases cc
WHERE ca.customer_id = cc.customer_id
  AND ca.status IN (
    'OPEN',
    'UNDER_INVESTIGATION',
    'ESCALATED',
    'REPORTING'
    );

-- Shared investigation journal.
CREATE TABLE aml_case_activities (
                                     id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                     case_id UUID NOT NULL
                                         REFERENCES aml_investigation_cases(id) ON DELETE RESTRICT,

                                     activity_type VARCHAR(40) NOT NULL
                                         CHECK (
                                             activity_type IN (
                                                               'CASE_OPENED',
                                                               'ALERT_LINKED',
                                                               'NOTE_ADDED',
                                                               'ASSIGNED',
                                                               'STATUS_CHANGED',
                                                               'ESCALATED',
                                                               'DECISION_RECORDED',
                                                               'REPORT_UPDATED',
                                                               'SYSTEM'
                                                 )
                                             ),

                                     message TEXT NOT NULL,

                                     actor_user_id UUID
                                         REFERENCES users(id) ON DELETE RESTRICT,

                                     related_alert_id UUID
                                         REFERENCES compliance_alerts(id) ON DELETE RESTRICT,

                                     created_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_aml_case_activities_case_created
    ON aml_case_activities(case_id, created_at DESC);

CREATE INDEX idx_aml_case_activities_actor
    ON aml_case_activities(actor_user_id, created_at DESC);

-- Add a readable opening event for migrated cases.
INSERT INTO aml_case_activities (
    case_id,
    activity_type,
    message,
    created_at
)
SELECT
    id,
    'CASE_OPENED',
    'Investigation case created during AML case-management migration.',
    created_at
FROM aml_investigation_cases;

-- Record every migrated alert association in the timeline.
INSERT INTO aml_case_activities (
    case_id,
    activity_type,
    message,
    related_alert_id,
    created_at
)
SELECT
    investigation_case_id,
    'ALERT_LINKED',
    'Existing AML alert linked to this investigation case.',
    id,
    created_at
FROM compliance_alerts
WHERE investigation_case_id IS NOT NULL;

-- A customer may have only one active investigation case at a time.
CREATE UNIQUE INDEX uk_aml_cases_one_active_per_customer
    ON aml_investigation_cases(customer_id)
    WHERE status IN (
        'OPEN',
        'UNDER_INVESTIGATION',
        'ESCALATED',
        'REPORTING'
    );
