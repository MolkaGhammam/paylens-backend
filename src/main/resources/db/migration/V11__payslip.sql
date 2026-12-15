-- Written when a run is calculated and read as is afterwards: a payslip is never recalculated.
CREATE TABLE payslip (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id          BIGINT         NOT NULL REFERENCES payroll_run (id),
    employee_id     BIGINT         NOT NULL REFERENCES employee (id),
    rule_version_id BIGINT         NOT NULL REFERENCES rule_version (id),
    gross           NUMERIC(15, 3) NOT NULL,
    net             NUMERIC(15, 3) NOT NULL,
    employer_cost   NUMERIC(15, 3) NOT NULL,
    calculated_at   TIMESTAMPTZ    NOT NULL,
    CONSTRAINT payslip_unique UNIQUE (run_id, employee_id)
);
