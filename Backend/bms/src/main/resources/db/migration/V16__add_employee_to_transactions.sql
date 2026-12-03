ALTER TABLE transactions
    ADD COLUMN employee_id UUID;

ALTER TABLE transactions
    ADD CONSTRAINT fk_transactions_employee
        FOREIGN KEY (employee_id)
            REFERENCES employees(id);