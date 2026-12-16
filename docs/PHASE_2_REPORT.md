# Phase 2 report

## Goal

Phase 2 had one goal: make the January 2027 payroll real. January has a leaver, a joiner, five monthly inputs and a new rule version. The [3-minute demo](DEMO.md) runs end to end on a fresh `docker compose up`.

## What was built

| # | Story | What works now |
| --- | --- | --- |
| — | Rule version 2027.1 | CSS goes from 0.5% to 1% on 1 January 2027. Three new parameters: 208 hours, a 75% overtime premium, 26 working days. A month uses the version in force on its first day; 2028 is refused (`NO_RULE_VERSION`). |
| — | Engine: segments | The base salary follows the days employed and the salary in force on each day ([ADR 0010](adr/0010-proration-by-segments.md)). |
| — | Engine: pay items | Bonus, overtime and unpaid absence change gross; one-off amounts are taxed once at the marginal rate. Expense reimbursement and salary advance are paid or taken back after tax ([ADR 0009](adr/0009-pay-items-and-one-off-tax.md)). |
| US-10 | Leavers | HR sets a leaving date. It cannot be before the hire date or land in an approved month. |
| US-11 | Raises on any day | A salary change can carry its start date. The employee screen shows the salary history. |
| US-12 | Monthly inputs | A new HR screen: one value per person, item and month. Refused for an approved month or someone not employed that month. A change sends a calculated run back to draft, and the history says why. |
| US-13 | Calculate January | Step 1 shows "7 of 7 ready, 5 inputs" and who joins or leaves. A negative net refuses the whole run, names the people, and saves nothing. |
| US-14 | Payslip | New lines for each item, "paid 15 of 31 days", and IRPP split into the salary part and the one-off part, read from stored inputs. |
| US-15 | Rules | Payroll sees 2026.1 and 2027.1 side by side, with the changed row marked. |
| US-16 | What changed | Each run lists the people whose net moved, biggest first, with the reason, then the rules that changed. The lines add up to the difference. |

The payroll runs list also has an "Open January 2027" button, since a month has to be opened from the interface.

## Numbers

| | |
| --- | --- |
| Pull requests | 10 in the plan: backend #13 to #22, frontend #10 to #16. |
| Tests | 177 in the backend (JUnit 5, Testcontainers), 215 in the frontend (Vitest, Testing Library). Phase 1 behaviour is unchanged; the few Phase 1 tests that used 2027 as a year with no rules now use 2028. |
| Migrations | V15 to V18: rule version 2027.1 and the new parameters, `pay_item`, `pay_input`, the `INPUTS_CHANGED` run event. |
| Reference results | January total net 12,760.198 (+1,340.766 vs December), gross 17,971.386, employer cost 21,039.101. Amira 2,447.226 (IRPP 684.029 = 535.001 + 149.028). Walid 15 of 31 days. December stays 11,419.432 on 2026.1. |

## Decisions taken during Phase 2

- **Youssef stays single with no children**, as in Phase 1. January is therefore 12,760.198 and his net 2,299.630.
- **The demo replays up to a set month.** `paylens.demo.approved-until` is 2026-12 for the demo and 2026-11 in tests, so Phase 1 tests still see December open.
- **The API still addresses employees by number**, not by internal id.
- **One extra error code**, `SALARY_BEFORE_HIRE`, refuses a raise dated before the hire date.
- **Employee comparisons use the salary on record, not gross**, so a bonus is never described as a raise.
- **Every run shows the same "What changed" list**, December included, instead of the Phase 1 one-line reason.
- **Reasons beyond the plan.** `OTHER` covers a net change with no input, salary or rule change behind it (a family change, for example).

## What is still fixture data, and why

Out of scope, as in Phase 1: My details, admin Users and Company, the Welcome screen's example amount, and the live estimate in Add employee.

## Open points

- **Payslip comparison sentence.** January says "+285.342 compared with December". It does not yet say why ("your 500.000 bonus, less the new 1% CSS").
- **To confirm with a payroll expert** (they are data, so changing them is a migration): the overtime premium for the 48-hour regime (25% or 75%), whether unpaid absence uses 26 days or the days of the month, and whether a 450.000 salary is legal under the 2027 SMIG (Nour Ayari is treated as part-time).
- **A leaver's yearly IRPP** is based on the prorated month, which slightly under-withholds. Year-end regularisation is a later phase.
- **The inputs screen** shows an "Add" button on every row, not only on rows without an input, so a second item can be added to the same person.

## What I learned

1. **Calculate everyone before saving anyone.** Refusing a run for one negative net is simple when the whole month is calculated in memory first.
2. **Store the split, not just the total.** Keeping the regular tax and the one-off tax on the IRPP line made "535.001 + 149.028" a read, not a second calculation.
3. **A bonus is not a raise.** Comparing gross mixed the two; comparing the salary on record keeps the sentences honest.
