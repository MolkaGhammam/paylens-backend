-- The fixed catalogue of monthly inputs (ADR-0009). Labels live in the frontend translations.
CREATE TABLE pay_item (
    code         VARCHAR(30) PRIMARY KEY,
    section      VARCHAR(12) NOT NULL,
    unit         VARCHAR(6)  NOT NULL,
    cnss_subject BOOLEAN     NOT NULL,
    tax_subject  BOOLEAN     NOT NULL,
    one_off      BOOLEAN     NOT NULL,
    sort_order   INTEGER     NOT NULL UNIQUE,
    CONSTRAINT pay_item_unit_check CHECK (unit IN ('AMOUNT', 'HOURS', 'DAYS'))
);

INSERT INTO pay_item (code, section, unit, cnss_subject, tax_subject, one_off, sort_order)
VALUES ('BONUS', 'EARNINGS', 'AMOUNT', TRUE, TRUE, TRUE, 1),
       ('OVERTIME', 'EARNINGS', 'HOURS', TRUE, TRUE, TRUE, 2),
       ('UNPAID_ABSENCE', 'EARNINGS', 'DAYS', TRUE, TRUE, TRUE, 3),
       ('EXPENSE_REIMBURSEMENT', 'AFTER_TAX', 'AMOUNT', FALSE, FALSE, FALSE, 4),
       ('SALARY_ADVANCE', 'AFTER_TAX', 'AMOUNT', FALSE, FALSE, FALSE, 5);
