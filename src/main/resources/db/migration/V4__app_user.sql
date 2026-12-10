CREATE TABLE app_user (
    id            BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    username      VARCHAR(100) NOT NULL UNIQUE,
    password_hash VARCHAR(100) NOT NULL,
    full_name     VARCHAR(100) NOT NULL,
    full_name_ar  VARCHAR(100) NOT NULL,
    role          VARCHAR(10)  NOT NULL
        CONSTRAINT app_user_role_check CHECK (role IN ('EMPLOYEE', 'HR', 'PAYROLL', 'ADMIN')),
    employee_id   BIGINT,
    locale        CHAR(2)      NOT NULL DEFAULT 'fr'
        CONSTRAINT app_user_locale_check CHECK (locale IN ('en', 'fr', 'ar'))
);

