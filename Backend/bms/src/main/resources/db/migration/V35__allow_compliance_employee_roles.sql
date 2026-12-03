
ALTER TABLE users
DROP CONSTRAINT chk_users_role;

ALTER TABLE users
    ADD CONSTRAINT chk_users_role
        CHECK (
            role IN (
                     'CUSTOMER',
                     'KYC_REVIEWER',
                     'BANK_STAFF',
                     'ADMIN',
                     'COMPLIANCE_OFFICER',
                     'PRINCIPAL_OFFICER'
                )
            );
