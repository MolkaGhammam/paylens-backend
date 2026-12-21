-- What the bank file and the payslip document need about the employer. The demo company row
-- keeps its Phase 0 name (the hello page shows it); legal_name is the name printed for the bank
-- and on payslips. All values are fictional.
ALTER TABLE company
    ADD COLUMN legal_name VARCHAR(200),
    ADD COLUMN address    VARCHAR(200),
    ADD COLUMN rib        CHAR(20)
        CONSTRAINT company_rib_check CHECK (rib ~ '^[0-9]{20}$');

UPDATE company
SET legal_name           = 'Medina Co. SARL',
    address              = 'Rue Hédi Zarrouk, 2026 Sidi Bou Said',
    rib                  = '99123000710042026049',
    cnss_employer_number = '0123456-78',
    tax_id               = '1234567/A/M/000';
