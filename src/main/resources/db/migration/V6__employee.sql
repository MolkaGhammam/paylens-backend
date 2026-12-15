-- A null marital_status means HR has not entered the family situation yet: payroll waits for it.
CREATE TABLE employee (
    id                BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    number            VARCHAR(10)  NOT NULL UNIQUE,
    first_name        VARCHAR(100) NOT NULL,
    last_name         VARCHAR(100) NOT NULL,
    hire_date         DATE         NOT NULL,
    end_date          DATE,
    marital_status    VARCHAR(10)
        CONSTRAINT employee_marital_status_check CHECK (marital_status IN ('SINGLE', 'MARRIED')),
    head_of_household BOOLEAN      NOT NULL DEFAULT FALSE,
    children          INTEGER
        CONSTRAINT employee_children_check CHECK (children >= 0),
    CONSTRAINT employee_dates_check CHECK (end_date IS NULL OR end_date >= hire_date)
);
