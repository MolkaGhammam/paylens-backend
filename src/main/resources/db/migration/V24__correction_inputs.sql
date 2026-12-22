-- The employees a correction is about, and the copy of their monthly inputs that HR edits. The
-- approved inputs (pay_input) are never touched.
CREATE TABLE correction_employee (
    run_id      BIGINT NOT NULL REFERENCES payroll_run (id),
    employee_id BIGINT NOT NULL REFERENCES employee (id),
    PRIMARY KEY (run_id, employee_id)
);

CREATE TABLE correction_input (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id      BIGINT         NOT NULL,
    employee_id BIGINT         NOT NULL,
    item_code   VARCHAR(30)    NOT NULL REFERENCES pay_item (code),
    value       NUMERIC(15, 3) NOT NULL CHECK (value > 0),
    entered_by  BIGINT         NOT NULL REFERENCES app_user (id),
    entered_at  TIMESTAMPTZ    NOT NULL,
    CONSTRAINT correction_input_unique UNIQUE (run_id, employee_id, item_code),
    FOREIGN KEY (run_id, employee_id) REFERENCES correction_employee (run_id, employee_id)
);
