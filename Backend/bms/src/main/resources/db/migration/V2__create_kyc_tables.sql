
CREATE TABLE kyc_submissions (
                                 id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                                 customer_id UUID NOT NULL
                                     REFERENCES customers(id),

                                 document_type VARCHAR(30) NOT NULL
                                     CHECK (document_type IN ('PASSPORT', 'DRIVING_LICENSE', 'VOTER_ID')),

                                 document_number VARCHAR(100) NOT NULL,

                                 document_file_path VARCHAR(500),

                                 status VARCHAR(20) NOT NULL DEFAULT 'PENDING'
                                     CHECK (status IN (
                                                       'PENDING',
                                                       'UNDER_REVIEW',
                                                       'VERIFIED',
                                                       'REJECTED',
                                                       'REQUIRES_CORRECTION'
                                         )),

                                 submitted_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP,

                                 updated_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_kyc_submissions_customer
    ON kyc_submissions (customer_id);

CREATE INDEX idx_kyc_submissions_status
    ON kyc_submissions (status);


CREATE TABLE kyc_reviews (
                             id UUID PRIMARY KEY DEFAULT gen_random_uuid(),

                             submission_id UUID NOT NULL
                                 REFERENCES kyc_submissions(id),

                             reviewer_user_id UUID NOT NULL
                                 REFERENCES users(id),

                             decision VARCHAR(30) NOT NULL
                                 CHECK (decision IN (
                                                     'VERIFIED',
                                                     'REJECTED',
                                                     'REQUIRES_CORRECTION'
                                     )),

                             comments TEXT,

                             reviewed_at TIMESTAMPTZ NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_kyc_reviews_submission
    ON kyc_reviews (submission_id);
