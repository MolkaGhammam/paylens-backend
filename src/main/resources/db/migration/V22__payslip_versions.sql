-- Version 0 is the payslip of the regular run; version n the one of correction n, which replaces
-- the previous version. Each payslip keeps the family situation it was calculated with, so a
-- correction recalculates with the month's family, not today's.
ALTER TABLE payslip
    ADD COLUMN version             INTEGER NOT NULL DEFAULT 0
        CONSTRAINT payslip_version_check CHECK (version >= 0),
    ADD COLUMN replaces_payslip_id BIGINT REFERENCES payslip (id),
    ADD COLUMN marital_status      VARCHAR(20)
        CONSTRAINT payslip_marital_status_check
            CHECK (marital_status IN ('SINGLE', 'HEAD_OF_HOUSEHOLD')),
    ADD COLUMN children            INTEGER
        CONSTRAINT payslip_children_check CHECK (children >= 0);

-- A family deduction of zero on the stored IRPP line means single without children; otherwise the
-- employee's situation is the one the payslip used (family changes reset calculated runs).
UPDATE payslip p
SET marital_status = CASE WHEN (l.inputs ->> 'familyDeduction')::NUMERIC = 0 THEN 'SINGLE'
                          WHEN e.head_of_household THEN 'HEAD_OF_HOUSEHOLD'
                          WHEN e.marital_status IS NOT NULL THEN 'SINGLE' END,
    children       = CASE WHEN (l.inputs ->> 'familyDeduction')::NUMERIC = 0 THEN 0
                          ELSE e.children END
FROM payslip_line l, employee e
WHERE l.payslip_id = p.id AND l.code = 'IRPP' AND e.id = p.employee_id;
