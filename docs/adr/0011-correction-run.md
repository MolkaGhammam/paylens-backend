# ADR 0011: A correction is a new run, not an edit

Status: accepted.

## Context

A mistake can be found after a month is approved and paid. Rewriting the approved run would change a payslip the employee already has and a bank file that was already sent.

## Decision

- **A correction is a `payroll_run` of kind `CORRECTION`**, numbered 1, 2... per period and linked to the run it corrects. It has the same lifecycle (draft, calculated, approved, paid) and the same history as a regular run.
- **Only monthly inputs are corrected**, for the employees payroll picks. Salary, family and dates are not corrected in Phase 3.
- **It opens only on an approved or paid month**, one at a time per period, with a reason of 3 to 200 characters. The reason is seen by payroll and HR, never by employees.
- **The inputs are copied** into the correction at opening. HR edits the copy; the approved inputs stay frozen.
- **Each corrected payslip is a new version** (`version` 1, 2...; 0 is the original), with `replaces_payslip_id` pointing at the one before. Nothing is updated or deleted.
- **The engine is the same pure engine.** It uses the month's rule version, the salary segments from the salary rows and the family situation stored on the previous payslip, not today's.
- **The difference is read from stored lines** (new version minus previous version). The net difference is what is paid. If every difference is 0.000, calculation is refused with `CORRECTION_NO_CHANGE`.
- **A negative difference** is shown as "to recover" and left out of the bank file.
- **Comparisons and "What changed"** use the latest approved version of each month.

## Why

One model and one lifecycle mean the history, the approval and the payment already work. Storing every version keeps the original provable, which payroll and audit need.

## Consequences

- Recovering an overpayment, and retro pay for salary changes, are later phases.
- Every correction writes events, even a change that is later undone, so the history shows what really happened.
