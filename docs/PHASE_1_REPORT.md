# Phase 1 report

## Goal

Phase 1 had one goal: make the December 2026 payroll real. The screens built in Phase 0 now run on:

- real sign-in;
- a real API;
- a tested payroll engine;
- PostgreSQL.

The [3-minute demo](DEMO.md) runs end to end on a fresh `docker compose up`.

## What was built

| # | Story | What works now |
| --- | --- | --- |
| US-01 | Sign in | Email and password, BCrypt, a JWT valid for 8 hours. There are four roles, and each API route checks the role. Five failed attempts lock a username for 15 minutes, and an unknown email takes as long to answer as a wrong password. |
| — | Payroll engine | A pure Java class: CNSS, IRPP on the yearly scale, CSS, net pay and employer cost. Rule version 2026.1 holds every rate and bracket as data. Each line keeps the inputs it came from. |
| US-02 | Employees | HR adds and edits employees. Salaries are effective-dated, so a raise is a new row, not an overwrite. Any dated change that would land in an approved month is refused (`PERIOD_LOCKED`). |
| US-03 | Open a run | Payroll opens a month. The readiness check lists who is missing a salary or a family situation ("5 of 6 ready"). |
| US-04 | Calculate | The engine writes one payslip per employee, with its lines and stored inputs. Recalculating replaces the payslips and never duplicates them. Any employee change sends a calculated run back to draft. |
| US-05 | Approve | Approval locks the run and records who approved it and when. An approved run cannot be calculated again. |
| US-06 | Payslips | Employees see a month only once it is approved. Before that it shows "not ready", with no amounts. |
| US-07 | "Why?" | Each step shows its rule, version, valid-from date, every stored input (including the IRPP brackets) and the formula in words, in three languages. Nothing is recalculated. |
| US-08 | History | Every open, calculation, back-to-draft and approval is stored with who and when, and shown newest first. |
| US-09 | Compare | Each payslip and each calculated run is set against the month before: the difference and the reason (salary change, joiner, leaver). |

On a fresh database, the dev profile replays the story through the real services: October and November approved at their story dates, Amira's November raise included, and December opened as a draft.

## Numbers

| | |
| --- | --- |
| Pull requests | 12 in the plan. Backend #1 to #11, frontend #1 to #8, plus one fix PR (rule values in plain notation). |
| Tests | 127 in the backend (JUnit 5, Testcontainers), 180 in the frontend (Vitest, Testing Library). |
| Migrations | V4 to V14: users, rules, employees, salaries, runs, payslips, lines, run events, user-employee link. |
| Reference results | Amira November net 2,161.884 and October 2,037.628. December total net 11,419.432 (+104.279 vs November), employer cost 18,614.130. November total 11,315.153, October 11,190.897. |

## Decisions taken during Phase 1

- **The engine is the source of truth.** No fixture or seed hard-codes a total.
- **Rounding** ([ADR 0008](adr/0008-rounding.md)): each line is rounded once, half up, to the millime, in `Money`. Intermediate values and stored inputs keep full precision.
- **Youssef is single with no children.** December's total is therefore 11,419.432.
- **Sarra's raise is seeded.** Her raise from 1,700.000 to 1,850.000 on 1 December is part of the seed, so the demo only fixes her family situation.
- **Salary edits take effect on the 1st.** "Edit salary" records the new gross from the 1st of the month after the latest approved month.
- **Some details were added beyond the plan's table list:**
  - `run_event` has a `detail` column (employee count, or who changed and from what to what), which the history screen needs.
  - `app_user` gained `employee_id`, which links Amira's account to her employee record.
  - The payslip API returns `taxes` (IRPP + CSS), so the browser never adds money.
- **The demo story runs in the `dev` profile** rather than a separate `demo` profile.
- **The backend and frontend were split into two repositories**, with their history kept.

## What is still fixture data, and why

Outside the plan's Phase 1 scope:

- My details, payroll Rules, admin Users and Company. They still read typed fixtures.
- The Welcome screen's example amount (Amira's November net). It is shown before anyone signs in, so it cannot come from the API.
- The live net estimate in Add employee. It is a labelled browser stand-in, because there is no estimate endpoint in the plan.

## Open points

- **CSS exemption:** confirm that the 5,000 TND exemption still applies in 2026. Press coverage of article 87 of the 2026 finance law does not say.
- **Article references:** confirm the IRPP code article numbers for professional expenses and family deductions.
- **September is not seeded.** The plan seeds October and November only, so Amira's October has nothing to compare with, and the runs list has no September row.
- **Phase 2 inputs need checking.** The Phase 2 prompt assumes Youssef is head of household with 2 children (11,433.391). Its January numbers need recomputing for "single, no children" before Phase 2 starts.
- **Small interface details:**
  - Switching language closes an opened "Show the calculation".
  - Names in run sentences use the Latin spelling in Arabic.

## What I learned

1. **Write the money rule down before building the engine.** Settling where rounding happens before writing the engine made every reference number match on the first full run. The one discrepancy (11,433.391) turned out to be a fixture assumption, not a calculation bug.
2. **Store explanations.** Storing each line's inputs as exact decimal strings made "Why?" and "compare" pure reads: the screens explain what was paid, not what the code would calculate today.
3. **Replay the demo story through the real services.** Seeding through the services rather than with SQL meant the history, the back-to-draft event and the comparisons all exist on a fresh database, with no special cases.
