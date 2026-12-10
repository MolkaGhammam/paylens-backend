-- Foundation schema (ADR 0002, 0004, 0005).
-- Money is NUMERIC(15,3): TND has three decimals. A currency code sits next to every amount.

CREATE EXTENSION IF NOT EXISTS btree_gist;

CREATE TABLE company (
    id                   BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name                 VARCHAR(200) NOT NULL,
    cnss_employer_number VARCHAR(20),
    tax_id               VARCHAR(30),
    default_language     CHAR(2)      NOT NULL DEFAULT 'fr'
        CONSTRAINT company_default_language_check CHECK (default_language IN ('en', 'fr', 'ar')),
    currency             CHAR(3)      NOT NULL DEFAULT 'TND',
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT now()
);

-- One row per company and calendar month. The period is the spine of payroll.
CREATE TABLE pay_period (
    id           BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    company_id   BIGINT        NOT NULL REFERENCES company (id),
    period_year  SMALLINT      NOT NULL,
    period_month SMALLINT      NOT NULL
        CONSTRAINT pay_period_month_check CHECK (period_month BETWEEN 1 AND 12),
    status       VARCHAR(20)   NOT NULL DEFAULT 'OPEN'
        CONSTRAINT pay_period_status_check CHECK (status IN ('OPEN', 'CALCULATED', 'APPROVED')),
    total_gross  NUMERIC(15, 3),
    total_net    NUMERIC(15, 3),
    currency     CHAR(3)       NOT NULL DEFAULT 'TND',
    CONSTRAINT pay_period_unique UNIQUE (company_id, period_year, period_month)
);

-- A set of payroll rules in force between two dates. valid_to is null while still in force.
-- No two versions of the same rule set may overlap in time.
CREATE TABLE rule_version (
    id         BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    rule_set   VARCHAR(30)  NOT NULL,
    version    VARCHAR(20)  NOT NULL,
    valid_from DATE         NOT NULL,
    valid_to   DATE,
    source     VARCHAR(300) NOT NULL,
    CONSTRAINT rule_version_unique UNIQUE (rule_set, version),
    CONSTRAINT rule_version_dates_check CHECK (valid_to IS NULL OR valid_to >= valid_from),
    CONSTRAINT rule_version_no_overlap EXCLUDE USING gist (
        rule_set WITH =,
        daterange(valid_from, valid_to, '[]') WITH &&
    )
);

INSERT INTO rule_version (rule_set, version, valid_from, valid_to, source)
VALUES ('TN_PAYROLL', '2026.1', DATE '2026-01-01', DATE '2026-12-31',
        'Loi de finances 2026 (JORT) and CNSS rates, as summarised by PwC Tax Summaries');
