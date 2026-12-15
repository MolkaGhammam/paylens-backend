-- inputs holds the values a line was calculated from, so "Why?" can explain it without
-- recalculating.
CREATE TABLE payslip_line (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    payslip_id BIGINT         NOT NULL REFERENCES payslip (id) ON DELETE CASCADE,
    position   INTEGER        NOT NULL,
    code       VARCHAR(30)    NOT NULL,
    section    VARCHAR(12)    NOT NULL,
    amount     NUMERIC(15, 3) NOT NULL,
    inputs     JSONB          NOT NULL DEFAULT '{}',
    CONSTRAINT payslip_line_unique UNIQUE (payslip_id, code)
);
