-- Rule version 2027.1: a copy of 2026.1 with CSS back to 1% (finance law 2027).
-- Also adds the three parameters Phase 2 needs to both versions; no existing value changes.

INSERT INTO rule_version (rule_set, version, valid_from, valid_to, source)
VALUES ('TN_PAYROLL', '2027.1', DATE '2027-01-01', DATE '2027-12-31',
        'Loi de finances 2027 (JORT): CSS 1% from 1 January 2027, 5,000 TND exemption kept');

INSERT INTO rule_parameter (rule_version_id, code, value)
SELECT n.id, p.code, CASE WHEN p.code = 'CSS_RATE' THEN 0.01 ELSE p.value END
FROM rule_parameter p
JOIN rule_version o ON o.id = p.rule_version_id AND o.rule_set = 'TN_PAYROLL' AND o.version = '2026.1'
JOIN rule_version n ON n.rule_set = 'TN_PAYROLL' AND n.version = '2027.1';

INSERT INTO irpp_bracket (rule_version_id, lower_bound, upper_bound, rate)
SELECT n.id, b.lower_bound, b.upper_bound, b.rate
FROM irpp_bracket b
JOIN rule_version o ON o.id = b.rule_version_id AND o.rule_set = 'TN_PAYROLL' AND o.version = '2026.1'
JOIN rule_version n ON n.rule_set = 'TN_PAYROLL' AND n.version = '2027.1';

-- 48-hour regime: 48 x 52 / 12 = 208 hours a month; overtime +75%; 26 working days a month.
INSERT INTO rule_parameter (rule_version_id, code, value)
SELECT v.id, p.code, p.value
FROM rule_version v,
     (VALUES ('HOURS_PER_MONTH', 208),
             ('OVERTIME_PREMIUM', 0.75),
             ('DAYS_PER_MONTH', 26)) AS p (code, value)
WHERE v.rule_set = 'TN_PAYROLL' AND v.version IN ('2026.1', '2027.1');
