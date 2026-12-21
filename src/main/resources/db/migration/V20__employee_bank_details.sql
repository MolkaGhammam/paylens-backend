-- The job title printed on the payslip, and the RIB salaries are paid to: 20 digits, the last
-- two a key over the first 18. Mehdi's RIB is missing on purpose: HR adds it in the demo story.
ALTER TABLE employee
    ADD COLUMN job_title VARCHAR(80),
    ADD COLUMN rib       CHAR(20)
        CONSTRAINT employee_rib_check CHECK (rib ~ '^[0-9]{20}$');

UPDATE employee e
SET job_title = s.job_title,
    rib       = s.rib
FROM (VALUES ('0008', 'Responsable financier', '99123000412008015856'),
             ('0017', 'Ingénieur commercial', '99045000263017072495'),
             ('0023', 'Chef de dépôt', '99210000884023039138'),
             ('0031', 'Chargée clientèle', '99123000557031086644'),
             ('0042', 'Comptable', '99045000421337004260'),
             ('0055', 'Réceptionniste (temps partiel)', '99210000119055061374'),
             ('0061', 'Développeur logiciel', NULL)) AS s (number, job_title, rib)
WHERE e.number = s.number;
