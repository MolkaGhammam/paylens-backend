-- HR's monthly inputs: at most one value per employee, item and period. value is TND, hours or
-- days, by the item's unit.
CREATE TABLE pay_input (
    id          BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    period      VARCHAR(7)     NOT NULL,
    employee_id BIGINT         NOT NULL REFERENCES employee (id),
    item_code   VARCHAR(30)    NOT NULL REFERENCES pay_item (code),
    value       NUMERIC(15, 3) NOT NULL CHECK (value > 0),
    entered_by  BIGINT         NOT NULL REFERENCES app_user (id),
    entered_at  TIMESTAMPTZ    NOT NULL,
    CONSTRAINT pay_input_unique UNIQUE (period, employee_id, item_code)
);
