# Paylens: Phase 2 plan

## Adjustments to the original plan

Decided before PR 1 (16 December 2026):

- **Youssef Gharbi stays single with no children**, as in Phase 1. The original plan assumed head of household with 2 children; every number below is recomputed for single: Youssef's January net is 2,299.630, January's total net 12,760.198, +1,340.766 compared with December (11,419.432). Gross and employer cost do not change.
- **Two repositories.** Work happens in `paylens-backend` and `paylens-frontend`, each branch from that repository's `main`. Each pull request is squash-merged once CI is green.
- **Employees are addressed by number** in the API (`/api/employees/0023/end-date`, `/api/periods/2027-01/inputs/0023/BONUS`), as in Phase 1.
- **The demo seed replays up to a configured month.** The dev demo approves December 2026 and starts on January 2027; the tests keep December 2026 open, so every Phase 1 test passes unchanged.
- **Employee and Rules screens** are built from the descriptions below; the Payslip, Run and Monthly inputs screens follow the prototypes in `paylens-frontend/docs/design/prototype/P2*.dc.html`.

## Goal and demo story

Phase 2 makes January 2027 payroll real: the month includes a leaver, a new joiner, monthly inputs and a new rule version. It adds 7 user stories (US-10 to US-16), one new screen and changes to five existing ones.

"Today" in the story is **28 January 2027**.

**The 3-minute demo Phase 2 must support, on real data:**

1. Karim (HR) records that Walid Chaabane leaves on 15 January 2027.
2. Karim opens **Monthly inputs** for January 2027 and enters 5 inputs: Amira a 500.000 bonus, Youssef 10 overtime hours, Sarra 2 days of unpaid absence, Hichem a 120.000 expense reimbursement, Walid a 200.000 salary advance.
3. Leila (payroll admin) opens the January 2027 run. It uses rule version **2027.1**. Step 1 shows "7 of 7 ready, 5 inputs".
4. Leila calculates: total net **12,760.198**, +1,340.766 compared with December. "What changed" lists Mehdi joined, Walid left on 15 January, Amira's bonus, Youssef's overtime, Sarra's absence, Hichem's reimbursement, and CSS going from 0.5% to 1%. She approves.
5. Amira opens her January payslip: net 2,447.226. She opens "Why?" on IRPP and sees 535.001 on her salary plus 149.028 on her bonus, taxed as a one-off. "Why?" on CSS shows rule 2027.1, 1%.

**Phase 2 is done when** this demo runs end to end on a fresh `docker compose up`, every acceptance criterion is an automated test that passes, all Phase 1 tests still pass unchanged, and CI is green.

## How Phase 2 payroll works, in plain words

A payslip is built in five layers, always in this order:

1. **Base salary for the days employed.** If the person worked the whole month on one salary, it's the monthly salary. If they joined, left or got a raise during the month, the month is cut into pieces ("segments"), and each piece pays its salary × its days ÷ days in the month.
2. **Monthly inputs that change gross.** Overtime and bonus are added. Unpaid absence is taken off. These change the gross, so they also change CNSS, IRPP and CSS.
3. **Withholdings.** CNSS on gross, then IRPP and CSS on taxable income, exactly as in Phase 1, with one addition: one-off amounts (bonus, overtime, absence) are taxed **once, at the person's marginal rate**, instead of being multiplied by 12 as if they happened every month.
4. **After-tax items.** An expense reimbursement is added and a salary advance is taken off, **after** tax. They are not salary, so they never touch CNSS, IRPP or CSS.
5. **Net to pay**, which can never be negative, and **employer cost**.

The rule version is chosen by the period: January 2027 uses 2027.1. Approved runs are never recalculated, so December 2026 stays on 2026.1 forever.

## Decisions settled before coding

| Topic | Decision | Why |
| --- | --- | --- |
| Pay items (ADR-0009) | A fixed catalogue of 5 items in table `pay_item`, each with flags: section, unit, subject to CNSS, subject to tax, one-off. Not editable in Phase 2. | Real payroll systems call these "rubriques". Flags make the engine generic without a rules language. |
| Inputs | At most one value per employee, item and period. Editing replaces the value. | Simple to enter, check and explain. |
| One-off tax (ADR-0009) | IRPP = tax(regular annual) ÷ 12 + [tax(regular annual + one-off after CNSS and professional expenses) − tax(regular annual)]. CSS uses the same split. | A 500 bonus must not be taxed as if it were 6,000 a year. With no one-off, the formula is exactly Phase 1's. |
| Proration (ADR-0010) | Base salary = Σ salary × calendar days of the segment ÷ calendar days in the month, rounded once. | One rule covers joiners, leavers and mid-month raises. |
| Hourly rate | Monthly salary ÷ 208 (48-hour regime: 48 × 52 ÷ 12). Stored as `HOURS_PER_MONTH`. | The 2027 SMIG for 48 hours, 582.400, is exactly 2.800 × 208. |
| Overtime | Hours × hourly rate × (1 + 75%). Stored as `OVERTIME_PREMIUM`. One rate in Phase 2. | Paylens' company works the 48-hour regime. Night, Sunday and holiday rates come later. |
| Daily rate | Monthly salary ÷ 26 for unpaid absence. Stored as `DAYS_PER_MONTH`. | Standard working days in a 6-day week. |
| Which salary | Overtime and absence use the salary valid on the person's first employed day of the month. | One clear rule, easy to explain in "Why?". |
| Rule version 2027.1 | Copy of 2026.1 with one change: `CSS_RATE` 0.01. Valid 1 Jan to 31 Dec 2027. | The 2027 finance law did not renew the 0.5% reduction. |
| New parameters | `HOURS_PER_MONTH` 208, `OVERTIME_PREMIUM` 0.75, `DAYS_PER_MONTH` 26 are added to **both** 2026.1 and 2027.1, in a new migration. No existing value changes. | 2026 runs had no inputs, so no approved result can change. |
| Net to pay | If net to pay is below zero, calculation is refused with `NEGATIVE_NET` for that employee. | A payslip can't ask the employee for money. |
| Leavers | An employee with `end_date` in the period is paid up to and including that day, then is no longer active. | Matches "active during the period" from Phase 1. |
| Story period | January 2027. Demo seed approves October, November and December 2026, and leaves January not opened. | The demo starts where Phase 1 ends. |

**Official sources to cite in the README and ADRs**

- CSS 1% from 1 January 2027, 5,000 TND exemption kept: [ilboursa, 12 Dec 2026](https://www.ilboursa.com/marches/la-contribution-sociale-de-solidarite-revient-a-1-a-partir-du-1er-janvier-2027_66307), [African Manager, 14 Dec 2026](https://africanmanager.com/loi-de-finances-2027-principaux-developpements-en-droit-du-travail-et-en-securite-sociale/).
- SMIG 2027, 582.400 (48 hours) and 493.304 (40 hours): same African Manager article (Decree no. 67 of 2026).
- IRPP scale, CNSS rates, professional expenses and family deductions: unchanged from Phase 1 sources.

**Still to confirm** (they don't block coding, because they are data): the overtime premium for the 48-hour regime in the Code du travail (sources disagree between 25% and 75%); whether unpaid absence uses 26 days or the days of the month; how a Tunisian payroll officer treats a leaver's annual IRPP (Phase 2 annualises the prorated salary, which slightly under-withholds; the year-end regularisation comes in a later phase); and whether a 450.000 salary is legal under the 2027 SMIG (Nour Ayari is treated as part-time in the story).

## Pay items

| Code | Section | Unit | CNSS | Tax | One-off | Line amount |
| --- | --- | --- | --- | --- | --- | --- |
| `BONUS` | Earnings | Amount | Yes | Yes | Yes | The amount |
| `OVERTIME` | Earnings | Hours | Yes | Yes | Yes | hours × salary ÷ 208 × 1.75 |
| `UNPAID_ABSENCE` | Earnings (negative) | Days | Yes | Yes | Yes | − days × salary ÷ 26 |
| `EXPENSE_REIMBURSEMENT` | After tax | Amount | No | No | No | + the amount |
| `SALARY_ADVANCE` | After tax | Amount | No | No | No | − the amount |

**Labels in three languages:**

| Code | English | French | Arabic |
| --- | --- | --- | --- |
| `BONUS` | Bonus | Prime | منحة |
| `OVERTIME` | Overtime | Heures supplémentaires | ساعات إضافية |
| `UNPAID_ABSENCE` | Unpaid absence | Absence non payée | غياب غير خالص |
| `EXPENSE_REIMBURSEMENT` | Expense reimbursement | Remboursement de frais | استرجاع مصاريف |
| `SALARY_ADVANCE` | Salary advance | Avance sur salaire | تسبقة على الأجر |
| Screen title | Monthly inputs | Éléments variables | العناصر المتغيرة |
| Leaving date | Leaving date | Date de sortie | تاريخ المغادرة |
| Days paid | Days paid | Jours payés | الأيام الخالصة |

## Payroll engine

Phase 2 extends the Phase 1 engine. r = round to 3 decimals, `HALF_UP`, only where shown. Every value comes from the rule version.

**Per employee and per month:**

1. `BASE_SALARY` = r(Σ salary × segment days ÷ days in month). Inputs stored: each segment (from, to, salary, days), days in month.
2. `OVERTIME` = r(hours × salary₁ ÷ `HOURS_PER_MONTH` × (1 + `OVERTIME_PREMIUM`)), where salary₁ is the salary on the first employed day.
3. `UNPAID_ABSENCE` = − r(days × salary₁ ÷ `DAYS_PER_MONTH`).
4. `BONUS` = the amount.
5. Gross = BASE_SALARY + OVERTIME + BONUS + UNPAID_ABSENCE. `CNSS_EMPLOYEE` = r(gross × 9.68%).
6. Regular annual after CNSS = BASE_SALARY × (1 − 9.68%) × 12. One-off after CNSS = (OVERTIME + BONUS + UNPAID_ABSENCE) × (1 − 9.68%). Full precision, no rounding.
7. Regular taxable = max(0, regular annual − min(10% × regular annual, 2,000) − family deduction).
   Total taxable = max(0, (regular annual + one-off) − min(10% × (regular annual + one-off), 2,000) − family deduction).
8. `IRPP` = r(tax(regular taxable) ÷ 12 + tax(total taxable) − tax(regular taxable)).
9. `CSS` = 0 if total taxable ≤ 5,000, else r(regular taxable × rate ÷ 12 + (total taxable − regular taxable) × rate).
10. `EXPENSE_REIMBURSEMENT` = + amount. `SALARY_ADVANCE` = − amount.
11. `NET_PAY` = gross − CNSS_EMPLOYEE − IRPP − CSS + reimbursement − advance. Below zero → `NEGATIVE_NET`.
12. `CNSS_EMPLOYER` = r(gross × 17.07%). `EMPLOYER_COST` = gross + CNSS_EMPLOYER. Reimbursements and advances are not payroll cost.

Each line stores its inputs, as in Phase 1. IRPP stores regular taxable, total taxable, tax on each, and the one-off part, so "Why?" can show "535.001 on your salary + 149.028 on your bonus".

**Reference tests.** All Phase 1 cases stay as they are under 2026.1. These are new, under 2027.1, January 2027 (31 days). All were checked against this exact rule with a script.

| Case | Family | Inputs | Base | Gross | IRPP | CSS | Net to pay | Employer cost |
| --- | --- | --- | ---: | ---: | ---: | ---: | ---: | ---: |
| Amira, no inputs | Single | None | 3,000.000 | 3,000.000 | 535.001 | 25.429 | 2,149.170 | 3,512.100 |
| Amira | Single | Bonus 500.000 | 3,000.000 | 3,500.000 | 684.029 | 29.945 | 2,447.226 | 4,097.450 |
| Youssef | Single | Overtime 10 h (252.404) | 3,000.000 | 3,252.404 | 610.232 | 27.709 | 2,299.630 | 3,807.589 |
| Sarra | Single | Absence 2 days (−142.308) | 1,850.000 | 1,707.692 | 200.034 | 13.835 | 1,328.518 | 1,999.195 |
| Walid, leaves 15 Jan | Head, 1 child | Advance 200.000 | 1,161.290 | 1,161.290 | 81.831 | 9.107 | 757.939 | 1,359.522 |
| Hichem | Head, 3 children | Reimbursement 120.000 | 5,200.000 | 5,200.000 | 1,214.890 | 44.800 | 3,556.950 | 6,087.640 |
| Nour | Single | None | 450.000 | 450.000 | 0.000 | 0.000 | 406.440 | 526.815 |
| Mehdi, joins 1 Jan | Single | None | 2,700.000 | 2,700.000 | 452.425 | 22.720 | 1,963.495 | 3,160.890 |
| Raise 3,000 to 3,300 on 16 Jan | Single | None | 3,154.839 | 3,154.839 | 581.152 | 26.828 | 2,241.471 | 3,693.370 |
| Nour | Single | Advance 500.000 | | | | | `NEGATIVE_NET` | |

**January 2027 totals:** gross 17,971.386, net to pay 12,760.198, employer cost 21,039.101. December 2026 net was 11,419.432, so the difference is +1,340.766.

## Story data

The 7 employees, as seeded. With these family situations the engine gives the Phase 1 December total, 11,419.432.

| No. | Employee | Monthly gross | Family | Phase 2 event |
| --- | --- | ---: | --- | --- |
| 0008 | Hichem Jaziri | 5,200.000 | Head, 3 children | Reimbursement 120.000 |
| 0017 | Youssef Gharbi | 3,000.000 | Single | Overtime 10 h |
| 0023 | Walid Chaabane | 2,400.000 | Head, 1 child | Leaves 15 Jan 2027, advance 200.000 |
| 0031 | Sarra Mejri | 1,850.000 | Single (fixed in December) | Absence 2 days |
| 0042 | Amira Ben Salah | 3,000.000 | Single | Bonus 500.000 |
| 0055 | Nour Ayari | 450.000 | Single | None |
| 0061 | Mehdi Karoui | 2,700.000 | Single | Joins 1 Jan 2027 |

If Mehdi is not in the Phase 1 seed, add him in PR 6. If his family situation in the seed differs, recompute his row and the totals with the engine and show me before going on.

**What changed, January vs December (net to pay):** Mehdi +1,963.495 (joined), Walid −1,038.766 (left 15 January, advance), Amira +285.342 (bonus), Youssef +137.746 (overtime), Sarra −104.651 (absence), Hichem +97.600 (reimbursement), Nour 0.000. CSS at 1% lowers every taxable payslip a little; the payslip's "Why?" shows it.

## Data model

One new table, one new column, new data. Every amount is `NUMERIC(15,3)`, hours and days `NUMERIC(6,2)`.

| Change | Main columns | Notes |
| --- | --- | --- |
| New table `pay_item` | code, section, unit, cnss_subject, tax_subject, one_off, sort_order | 5 rows, seeded by migration. Labels live in the frontend translation files. |
| New table `pay_input` | period, employee_id, item_code, value, entered_by, entered_at | Unique (period, employee_id, item_code). `value` is hours, days or TND by the item's unit. |
| `employee.end_date` | Already exists; now editable through the API | Must be on or after `hire_date`. |
| `salary.valid_from` | Already exists; any day of the month is now allowed | Phase 1 used only the salary on day 1. |
| `rule_version` 2027.1 | Copy of 2026.1 parameters and brackets, `CSS_RATE` 0.01 | New migration. |
| `rule_parameter` | `HOURS_PER_MONTH` 208, `OVERTIME_PREMIUM` 0.75, `DAYS_PER_MONTH` 26, in 2026.1 and 2027.1 | Additive only. |
| `run_event.type` | Add `INPUTS_CHANGED` | Written when an input changes in a calculated run (the run goes back to draft). |

## API

8 new endpoints and 4 changed ones. Same rules as Phase 1: codes, not sentences; amounts as 3-decimal strings.

| Method and path | Role | Story | Screen |
| --- | --- | --- | --- |
| `GET /api/pay-items` | HR, Payroll | US-12 | Monthly inputs |
| `GET /api/periods/{period}/inputs` | HR, Payroll | US-12 | Monthly inputs |
| `PUT /api/periods/{period}/inputs/{employeeId}/{itemCode}` | HR | US-12 | Monthly inputs |
| `DELETE /api/periods/{period}/inputs/{employeeId}/{itemCode}` | HR | US-12 | Monthly inputs |
| `PUT /api/employees/{id}/end-date` | HR | US-10 | Employee |
| `GET /api/rule-versions` | Payroll | US-15 | Rules |
| `GET /api/rule-versions/{code}` | Payroll | US-15 | Rules |
| `GET /api/runs/{period}/changes` | Payroll | US-16 | Run, step 2 |
| `POST /api/employees/{id}/salaries` (changed) | HR | US-11 | Employee |
| `GET /api/runs/{period}` (changed) | Payroll | US-13 | Run, step 1 adds `inputCount` and the rule version code |
| `POST /api/runs/{period}/calculate` (changed) | Payroll | US-13 | Refused with `NEGATIVE_NET` and the employee ids |
| `GET /api/me/payslips/{period}` (changed) | Employee | US-14 | Payslip adds the new lines and `daysPaid` / `daysInPeriod` |

**New error codes:** `INPUT_PERIOD_LOCKED` (run approved), `EMPLOYEE_NOT_ACTIVE` (input for someone not employed that month), `INPUT_VALUE_INVALID` (zero, negative, too many decimals, absence over 26 days), `END_DATE_BEFORE_HIRE`, `END_DATE_IN_LOCKED_PERIOD`, `SALARY_IN_LOCKED_PERIOD`, `NEGATIVE_NET`. `NO_RULE_VERSION` stays for 2028.

## Screens

PR 1 builds these on fixtures, following `INTERFACE.md`. They are the prototype for Phase 2; I review them before any logic is written.

**1. Monthly inputs (new, HR), `/hr/inputs/2027-01`**

```
Paylens   Employees  Monthly inputs                       EN FR ع   Karim Haddad · Sign out

Monthly inputs                                   [ January 2027 v ]
5 inputs                                         <- the one big number

Hichem Jaziri      Expense reimbursement   120.000        Edit
Youssef Gharbi     Overtime                10 h           Edit
Walid Chaabane     Salary advance          200.000        Edit   Leaves 15 Jan
Sarra Mejri        Unpaid absence          2 days         Edit
Amira Ben Salah    Bonus                   500.000        Edit
Nour Ayari         —                                      Add
Mehdi Karoui       —                                      Add    Joined 1 Jan
```

- One row per employee active in the period, in the employees list order.
- "Add" or "Edit" opens a small panel in 2 steps: **1 Item** (the 5 items as choices), **2 Value** (one field; the unit shows next to it: TND, h or days). Save closes the panel.
- An employee can have several items; each shows on its own line under their name.
- If the run is approved, the screen is read-only and one line says "January 2027 is approved and locked."

**2. Employee (changed, HR)**

- New "Leaving date" field under the hire date, with "Save". After saving, the employee row in the list shows "Leaves 15 Jan".
- Salary history accepts any start date. A raise on 16 January shows as two rows: 3,000.000 from 1 Jan, 3,300.000 from 16 Jan.

**3. Payroll run (changed, Payroll admin)**

- Step 1 (Check) adds one line under the readiness count: "5 inputs from HR · rules 2027.1".
- Step 2 (Calculate) keeps the big total. "Compared with December" now opens **What changed**: one line per employee whose net changed, biggest first, with the reason in words ("Mehdi Karoui joined on 1 January", "Amira Ben Salah: bonus 500.000"). One last line: "CSS 0.5% → 1% (rules 2027.1)".
- If calculation is refused, step 2 shows one attention line: "Nour Ayari: net to pay would be negative. Check the salary advance."

**4. Payslip (changed, Employee)**

- New lines appear in their sections: Overtime, Bonus and Unpaid absence under earnings; Expense reimbursement and Salary advance in a small "After tax" group just above net to pay.
- Under the base salary, when the month was not full: "15 of 31 days paid".
- "Why?" on each new line shows the formula with the person's numbers: "10 h × 3,000.000 ÷ 208 × 1.75 = 252.404".
- "Why?" on IRPP, when there is a one-off: "535.001 on your salary + 149.028 on your bonus, taxed once".

**5. Rules (changed, Payroll admin)**

- Goes live, read-only. Two columns: 2026.1 and 2027.1. Only CSS differs; that row uses the lavender selected style so the change is seen first. No editing in Phase 2.

## Stories and acceptance criteria

1. **US-10 Record a leaver.** As HR, I set an employee's leaving date.
   - Walid, leaving 15 January: base salary 1,161.290, "15 of 31 days paid".
   - Walid is not in the February 2027 run.
   - A leaving date before the hire date is refused (`END_DATE_BEFORE_HIRE`); one inside an approved period is refused (`END_DATE_IN_LOCKED_PERIOD`).
2. **US-11 Change a salary on any day.** As HR, I add a salary from any date.
   - 3,000.000, then 3,300.000 from 16 January: base 3,154.839, net 2,241.471.
   - A salary starting inside an approved period is refused (`SALARY_IN_LOCKED_PERIOD`).
3. **US-12 Enter monthly inputs.** As HR, I enter, change or remove an input for an employee and a period.
   - Values must be greater than zero; amounts have at most 3 decimals, hours and days at most 2; absence is at most 26 days (`INPUT_VALUE_INVALID`).
   - An input for someone not employed that month is refused (`EMPLOYEE_NOT_ACTIVE`).
   - Changing an input in a calculated run sends it back to draft and writes `INPUTS_CHANGED`.
   - After approval, every change is refused (`INPUT_PERIOD_LOCKED`).
4. **US-13 Calculate with inputs.** As the payroll admin, I calculate January 2027.
   - Every reference case in the engine table matches to the millime.
   - January totals: net 12,760.198, employer cost 21,039.101.
   - A negative net refuses the whole calculation and names the employee (`NEGATIVE_NET`); nothing is saved.
   - All Phase 1 reference cases still pass under 2026.1.
5. **US-14 Read the new lines.** As an employee, I see my January payslip with the new lines in the right sections.
   - Amira: bonus 500.000, gross 3,500.000, IRPP 684.029, net 2,447.226.
   - "Why?" on IRPP shows 535.001 + 149.028, read from stored inputs, never recalculated.
   - All lines show in EN, FR and AR, with Arabic RTL.
6. **US-15 Use the right rule version.** As the payroll admin, I see that each period uses the version valid for it.
   - January 2027 uses 2027.1; December 2026 stays on 2026.1 and is never recalculated.
   - Opening 2028-01 is refused with `NO_RULE_VERSION`.
   - The Rules screen shows both versions, read-only, and the CSS difference.
7. **US-16 See what changed.** As the payroll admin, I see why the total moved since last month.
   - The January list shows the 6 employees whose net changed, biggest change first, each with its reason code (`JOINED`, `LEFT`, `INPUT`, `SALARY_CHANGED`, `RULE_VERSION_CHANGED`).
   - The differences add up to +1,340.766.

## Build order

10 small pull requests, one per row, each branched from `main` in the repository it changes and merged back into it. Each leaves the app working.

| # | Branch | Delivers | Key tests |
| --- | --- | --- | --- |
| 1 | `feature/phase-2-prototype` | The 5 new or changed screens on fixtures, in 3 languages; `docs/PHASE_2_PLAN.md` | Screens render in EN, FR, AR; no Phase 1 screen changes |
| 2 | `feature/rule-version-2027` | Rule version 2027.1, the 3 new parameters, version chosen by period | 2027 opens; 2028 refused; Amira no inputs 2027 = 2,149.170 |
| 3 | `feature/engine-segments` | Base salary by segments | Walid 1,161.290; raise case 3,154.839; Phase 1 cases unchanged |
| 4 | `feature/engine-pay-items` | `pay_item` catalogue; overtime, absence, bonus, after-tax items; one-off tax; `NEGATIVE_NET` | Every row of the engine table |
| 5 | `feature/us-10-11-leavers-and-raises` | Leaving date and any-day salary changes; Employee screen live | US-10, US-11 criteria |
| 6 | `feature/us-12-monthly-inputs` | `pay_input`, its API; Monthly inputs screen live | US-12 criteria |
| 7 | `feature/us-13-calculate-january` | Run uses inputs and segments; step 1 and refusal line live; demo seed moved to end of December | January totals; negative net refused; nothing saved on refusal |
| 8 | `feature/us-14-15-payslip-and-rules` | New payslip lines and "Why?"; Rules screen live | US-14, US-15 criteria |
| 9 | `feature/us-16-what-changed` | `/changes` endpoint; "What changed" live | Differences add up to +1,340.766 |
| 10 | `release/phase-2` | README, ADR-0009, ADR-0010, demo script, report | The 3-minute demo runs on a fresh `docker compose up` |

## Out of scope for Phase 2

Each of these is a later phase, not a forgotten detail: night, Sunday and holiday overtime rates; the 40-hour regime; paid leave and sick leave; seniority bonus and 13th month; recurring allowances such as transport; corrections to approved runs; year-end IRPP regularisation; PDF payslips; CNSS and tax declarations; bank transfer files; editing rule versions or pay items from the screen.

## Definition of done, per PR

The acceptance criteria pass as automated tests, all Phase 1 tests still pass, the screen works in EN, FR and AR (RTL) and matches its PR 1 prototype, CI is green, and the README or an ADR is updated when a decision changed.
