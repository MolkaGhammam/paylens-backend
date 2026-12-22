-- The transfers a bank file asks for: who is paid, to which account, how much. Written with the
-- file, replaced when the file is written again, frozen once the run is paid. The RIB is copied so
-- the file stays the proof even if the employee's account changes later.
CREATE TABLE payment_transfer (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id      BIGINT         NOT NULL REFERENCES payroll_run (id),
    employee_id BIGINT         NOT NULL REFERENCES employee (id),
    rib         CHAR(20)       NOT NULL CHECK (rib ~ '^[0-9]{20}$'),
    amount      NUMERIC(15, 3) NOT NULL CHECK (amount > 0),
    CONSTRAINT payment_transfer_unique UNIQUE (run_id, employee_id)
);

-- Payments and corrections show in the period's history too.
ALTER TABLE run_event ALTER COLUMN type TYPE VARCHAR(30);
ALTER TABLE run_event DROP CONSTRAINT run_event_type_check;
ALTER TABLE run_event ADD CONSTRAINT run_event_type_check
    CHECK (type IN ('OPENED', 'CALCULATED', 'BACK_TO_DRAFT', 'INPUTS_CHANGED', 'APPROVED',
                    'PAYMENT_FILE_CREATED', 'PAID', 'CORRECTION_OPENED', 'CORRECTION_INPUTS_CHANGED'));
