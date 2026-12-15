-- The fictional employees of the demo story. Sarra's family situation is missing on purpose:
-- it is what blocks the December run until HR fills it in.
INSERT INTO employee (number, first_name, last_name, hire_date, marital_status, head_of_household, children)
VALUES ('0008', 'Hichem', 'Jaziri', DATE '2019-09-02', 'MARRIED', TRUE, 3),
       ('0017', 'Youssef', 'Gharbi', DATE '2021-02-15', 'SINGLE', FALSE, 0),
       ('0023', 'Walid', 'Chaabane', DATE '2022-10-03', 'MARRIED', TRUE, 1),
       ('0031', 'Sarra', 'Mejri', DATE '2025-06-15', NULL, FALSE, NULL),
       ('0042', 'Amira', 'Ben Salah', DATE '2024-03-01', 'SINGLE', FALSE, 0),
       ('0055', 'Nour', 'Ayari', DATE '2026-02-02', 'SINGLE', FALSE, 0),
       ('0061', 'Mehdi', 'Karoui', DATE '2027-01-01', 'SINGLE', FALSE, 0);

INSERT INTO salary (employee_id, monthly_gross, valid_from)
SELECT e.id, s.gross, s.valid_from
FROM employee e
JOIN (VALUES ('0008', 5200.000, DATE '2026-01-01'),
             ('0017', 3000.000, DATE '2025-07-01'),
             ('0023', 2250.000, DATE '2022-10-03'),
             ('0023', 2400.000, DATE '2026-01-01'),
             ('0031', 1700.000, DATE '2025-06-15'),
             ('0031', 1850.000, DATE '2026-12-01'),
             ('0042', 2800.000, DATE '2024-03-01'),
             ('0042', 3000.000, DATE '2026-11-01'),
             ('0055', 450.000, DATE '2026-02-02'),
             ('0061', 2700.000, DATE '2027-01-01')) AS s (number, gross, valid_from)
    ON s.number = e.number;
