-- A changed input sends a calculated run back to draft, like an employee change.
ALTER TABLE run_event DROP CONSTRAINT run_event_type_check;
ALTER TABLE run_event ADD CONSTRAINT run_event_type_check
    CHECK (type IN ('OPENED', 'CALCULATED', 'BACK_TO_DRAFT', 'INPUTS_CHANGED', 'APPROVED'));
