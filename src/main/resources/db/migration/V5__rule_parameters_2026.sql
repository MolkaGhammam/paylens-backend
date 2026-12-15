-- Rule version 2026.1 as data: the engine reads every rate, amount and bracket from here.
-- Rates are fractions (0.0968 is 9.68%). Amounts are TND per year.

CREATE TABLE rule_parameter (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rule_version_id BIGINT         NOT NULL REFERENCES rule_version (id),
    code            VARCHAR(40)    NOT NULL,
    value           NUMERIC(15, 6) NOT NULL,
    CONSTRAINT rule_parameter_unique UNIQUE (rule_version_id, code)
);

CREATE TABLE irpp_bracket (
    id              BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rule_version_id BIGINT        NOT NULL REFERENCES rule_version (id),
    lower_bound     NUMERIC(15, 3) NOT NULL,
    upper_bound     NUMERIC(15, 3),
    rate            NUMERIC(7, 6)  NOT NULL,
    CONSTRAINT irpp_bracket_unique UNIQUE (rule_version_id, lower_bound),
    CONSTRAINT irpp_bracket_bounds_check CHECK (upper_bound IS NULL OR upper_bound > lower_bound)
);

INSERT INTO rule_parameter (rule_version_id, code, value)
SELECT v.id, p.code, p.value
FROM rule_version v,
     (VALUES ('CNSS_EMPLOYEE_RATE', 0.0968),
             ('CNSS_EMPLOYER_RATE', 0.1707),
             ('PRO_EXPENSES_RATE', 0.10),
             ('PRO_EXPENSES_CAP', 2000),
             ('HEAD_OF_HOUSEHOLD', 300),
             ('CHILD', 100),
             ('CHILD_MAX', 4),
             ('CSS_RATE', 0.005),
             ('CSS_THRESHOLD', 5000)) AS p (code, value)
WHERE v.rule_set = 'TN_PAYROLL' AND v.version = '2026.1';

-- Loi n° 2024-48 du 9 décembre 2024, article 36, in force from 1 January 2025.
INSERT INTO irpp_bracket (rule_version_id, lower_bound, upper_bound, rate)
SELECT v.id, b.lower_bound, b.upper_bound, b.rate
FROM rule_version v,
     (VALUES (0, 5000, 0),
             (5000, 10000, 0.15),
             (10000, 20000, 0.25),
             (20000, 30000, 0.30),
             (30000, 40000, 0.33),
             (40000, 50000, 0.36),
             (50000, 70000, 0.38),
             (70000, NULL, 0.40)) AS b (lower_bound, upper_bound, rate)
WHERE v.rule_set = 'TN_PAYROLL' AND v.version = '2026.1';
