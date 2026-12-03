ALTER TABLE loan_repayment_schedule
DROP CONSTRAINT chk_schedule_status;

ALTER TABLE loan_repayment_schedule
    ADD CONSTRAINT chk_schedule_status
        CHECK (
            status IN (
                       'PENDING',
                       'PAID',
                       'OVERDUE',
                       'CANCELLED'
                )
            );
