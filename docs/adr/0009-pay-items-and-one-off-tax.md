# ADR 0009: Pay items from a fixed catalogue, one-off amounts taxed once

Status: accepted.

## Context

Phase 2 adds monthly inputs: a bonus, overtime, unpaid absence, an expense reimbursement and a salary advance. Each one has different effects. Some change gross, and so CNSS, IRPP and CSS. Others are paid or taken back after tax. If a one-off bonus were treated like salary, the yearly tax method of Phase 1 would multiply it by 12 and over-withhold.

## Decision

- **A fixed catalogue.** Table `pay_item` holds the 5 items with flags: section (`EARNINGS` or `AFTER_TAX`), unit (`AMOUNT`, `HOURS`, `DAYS`), subject to CNSS, subject to tax, one-off. It is not editable in Phase 2. The engine reads the flags; no item has its own code path for tax.
- **One value per person, item and month.** HR enters it in `pay_input`. An approved month refuses changes (`INPUT_PERIOD_LOCKED`); a person not employed that month is refused (`EMPLOYEE_NOT_ACTIVE`). Any change sends a calculated run back to draft.
- **Amounts from the rule version.** Overtime = hours × salary ÷ `HOURS_PER_MONTH` × (1 + `OVERTIME_PREMIUM`). Unpaid absence = − days × salary ÷ `DAYS_PER_MONTH`. Bonus, reimbursement and advance are the amount entered.
- **One-off amounts are taxed once, at the marginal rate.**
  - Regular yearly income = base salary after CNSS × 12, as in Phase 1.
  - Total yearly income = regular + the one-off items after CNSS.
  - IRPP = r(tax(regular) ÷ 12 + tax(total) − tax(regular)).
  - CSS applies the rate to regular ÷ 12 + the one-off part, when total yearly income is above the threshold.
- **The split is stored.** The IRPP line stores `regularTax`, `oneOffTax` and the items, so "Why?" shows 535.001 on the salary plus 149.028 on the bonus without recalculating.
- **After-tax items never touch withholdings.** The reimbursement is added to net, the advance taken off.
- **Net can never be negative.** If anyone's net would be below zero, the whole calculation is refused with `NEGATIVE_NET` and the people concerned, and nothing is saved.

## Why

Flags keep the engine generic without a rules language, and match how payroll systems describe items ("rubriques"). Taxing a one-off once at the marginal rate is how a monthly withholding treats an exceptional payment; multiplying it by 12 would withhold far too much in that month.

## Consequences

- Adding an item is a migration and a test, not an engine change, as long as the existing flags describe it.
- Night, Sunday and holiday overtime, paid leave and recurring allowances are later phases.
