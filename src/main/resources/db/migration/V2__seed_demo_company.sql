-- One fictional company with two periods, matching the storyline in docs/design/INTERFACE.md.

INSERT INTO company (name, cnss_employer_number, tax_id, default_language)
VALUES ('Medina Co. SARL (demo company)', '0000000-00', '0000000/A/M/000', 'fr');

INSERT INTO pay_period (company_id, period_year, period_month, status, total_gross, total_net)
SELECT id, 2026, 11, 'APPROVED', NULL, 11329.112 FROM company;

INSERT INTO pay_period (company_id, period_year, period_month, status)
SELECT id, 2026, 12, 'OPEN' FROM company;
