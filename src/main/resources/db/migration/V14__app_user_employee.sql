-- An employee's sign-in reads only that employee's payslips.
ALTER TABLE app_user
    ADD CONSTRAINT app_user_employee_fk FOREIGN KEY (employee_id) REFERENCES employee (id),
    ADD CONSTRAINT app_user_employee_unique UNIQUE (employee_id);
