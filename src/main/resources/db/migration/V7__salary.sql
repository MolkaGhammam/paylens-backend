-- One row per change. A run uses the salary valid on the first day of its period.
CREATE TABLE salary (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    employee_id   BIGINT         NOT NULL REFERENCES employee (id),
    monthly_gross NUMERIC(15, 3) NOT NULL
        CONSTRAINT salary_gross_check CHECK (monthly_gross > 0),
    valid_from    DATE           NOT NULL,
    CONSTRAINT salary_unique UNIQUE (employee_id, valid_from)
);
