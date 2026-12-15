-- One run per month. A run is opened, calculated (maybe again), then approved and locked.
CREATE TABLE payroll_run (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    period      VARCHAR(7)  NOT NULL UNIQUE
        CONSTRAINT payroll_run_period_check CHECK (period ~ '^[0-9]{4}-(0[1-9]|1[0-2])$'),
    status      VARCHAR(10) NOT NULL DEFAULT 'DRAFT'
        CONSTRAINT payroll_run_status_check CHECK (status IN ('DRAFT', 'CALCULATED', 'APPROVED')),
    opened_by   BIGINT      NOT NULL REFERENCES app_user (id),
    opened_at   TIMESTAMPTZ NOT NULL,
    approved_by BIGINT REFERENCES app_user (id),
    approved_at TIMESTAMPTZ,
    CONSTRAINT payroll_run_approval_check
        CHECK ((status = 'APPROVED') = (approved_by IS NOT NULL AND approved_at IS NOT NULL))
);
