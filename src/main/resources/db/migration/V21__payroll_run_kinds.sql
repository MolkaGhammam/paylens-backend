-- A month has one regular run and may have corrections, numbered 1, 2... A correction is a run of
-- its own, linked to the run it corrects, with a reason. Approved runs can then be paid.
ALTER TABLE payroll_run
    ADD COLUMN kind            VARCHAR(10) NOT NULL DEFAULT 'REGULAR'
        CONSTRAINT payroll_run_kind_check CHECK (kind IN ('REGULAR', 'CORRECTION')),
    ADD COLUMN correction_no   INTEGER
        CONSTRAINT payroll_run_correction_no_check CHECK (correction_no > 0),
    ADD COLUMN corrects_run_id BIGINT REFERENCES payroll_run (id),
    ADD COLUMN reason          VARCHAR(200),
    ADD COLUMN paid_on         DATE,
    ADD COLUMN paid_by         BIGINT REFERENCES app_user (id),
    ADD COLUMN paid_at         TIMESTAMPTZ;

ALTER TABLE payroll_run DROP CONSTRAINT payroll_run_status_check;
ALTER TABLE payroll_run ADD CONSTRAINT payroll_run_status_check
    CHECK (status IN ('DRAFT', 'CALCULATED', 'APPROVED', 'PAID'));

ALTER TABLE payroll_run DROP CONSTRAINT payroll_run_approval_check;
ALTER TABLE payroll_run ADD CONSTRAINT payroll_run_approval_check
    CHECK ((status IN ('APPROVED', 'PAID')) = (approved_by IS NOT NULL AND approved_at IS NOT NULL));

ALTER TABLE payroll_run ADD CONSTRAINT payroll_run_paid_check
    CHECK ((status = 'PAID') = (paid_on IS NOT NULL AND paid_by IS NOT NULL AND paid_at IS NOT NULL));

ALTER TABLE payroll_run ADD CONSTRAINT payroll_run_correction_check
    CHECK ((kind = 'CORRECTION') = (correction_no IS NOT NULL AND corrects_run_id IS NOT NULL
                                    AND reason IS NOT NULL));

-- One regular run per month, corrections numbered once per month, one open correction at a time.
ALTER TABLE payroll_run DROP CONSTRAINT payroll_run_period_key;
CREATE UNIQUE INDEX payroll_run_one_regular ON payroll_run (period) WHERE kind = 'REGULAR';
ALTER TABLE payroll_run ADD CONSTRAINT payroll_run_correction_unique UNIQUE (period, correction_no);
CREATE UNIQUE INDEX payroll_run_one_open_correction ON payroll_run (period)
    WHERE kind = 'CORRECTION' AND status IN ('DRAFT', 'CALCULATED');
