-- What happened to each run, who did it and when. Rows are only ever added.
-- detail holds what the history screen shows beside the type: the headcount of a calculation,
-- or the employee change that sent a calculated run back to draft.
CREATE TABLE run_event (
    id      BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    run_id  BIGINT      NOT NULL REFERENCES payroll_run (id),
    type    VARCHAR(20) NOT NULL CHECK (type IN ('OPENED', 'CALCULATED', 'BACK_TO_DRAFT', 'APPROVED')),
    user_id BIGINT      NOT NULL REFERENCES app_user (id),
    at      TIMESTAMPTZ NOT NULL,
    detail  JSONB
);

CREATE INDEX run_event_run ON run_event (run_id);

-- Runs opened before this table existed keep the two facts payroll_run already records.
INSERT INTO run_event (run_id, type, user_id, at)
SELECT id, 'OPENED', opened_by, opened_at FROM payroll_run;

INSERT INTO run_event (run_id, type, user_id, at)
SELECT id, 'APPROVED', approved_by, approved_at FROM payroll_run WHERE status = 'APPROVED';
