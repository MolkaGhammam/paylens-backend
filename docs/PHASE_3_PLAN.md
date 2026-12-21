# Phase 3 plan

## Goal and demo story

Phase 3 closes the payroll loop: an approved month gets **paid**, and a mistake found after approval gets **corrected without rewriting history**. It adds 7 user stories (US-17 to US-23), two new screens (Correction, Payslip PDF) and changes five existing ones.

The story runs from **31 January to 5 February 2027**.

**The 4-minute demo Phase 3 must support, on real data:**

1. Karim (HR) opens Mehdi Karoui: his bank account is missing. He types a RIB with a typo in the key, gets "The last 2 digits (the key) don't match", fixes it and saves.
2. Leila (payroll) opens January 2027 (approved, not paid). Pay January: step 1 shows 7 transfers, 12,760.198 TND, and she downloads the bank file. Step 2: payment date 31 January 2027, Mark as paid. The door says Paid.
3. Amira's bonus should have been 700.000, not 500.000, and Youssef worked 16 hours of overtime, not 10. Leila opens **correction 1** for January with a reason and picks Amira and Youssef.
4. Karim opens Monthly inputs: January 2027, correction 1. Only Amira and Youssef can be edited. He changes the bonus to 700.000 and the overtime to 16 h.
5. Leila calculates correction 1: **+209.498** (Amira +119.221, Youssef +90.277), employer cost +411.434. She approves, downloads the bank file (2 transfers, 209.498), and marks it paid on 5 February. The original January run still says 12,760.198. The history shows every step.
6. Amira opens her January payslip: **2,566.447**, "Corrected on 4 February", with the original one click away. She clicks Download PDF and saves the French *bulletin de paie*.

**Phase 3 is done when** this demo runs end to end on a fresh `docker compose up`, every acceptance criterion is an automated test that passes, all Phase 1 and 2 tests still pass unchanged, and CI is green.

## How Phase 3 works, in plain words

**Paying.** After approval, Paylens writes a bank transfer file: one line per employee with their RIB and net to pay, and a total. The payroll admin sends it to the bank (outside Paylens), then records the date the bank paid. The run becomes **Paid**. The file is the proof of who was paid, to which account, and how much.

**Correcting.** An approved run is never changed. Instead, the payroll admin opens a **correction run** for the same month and picks the employees who need it. Paylens copies their monthly inputs. HR fixes the inputs. The correction recalculates those employees for that month, with the month's rule version and the family situation stored on their original payslip, and stores the result as a **new version** of their payslip. The difference between the new version and the previous one is what gets paid, with its own bank file. The original payslip, run and file stay exactly as they were.

**The PDF.** The official payslip is a print-ready page drawn by the frontend from stored data, in the user's language, with the legal mentions. The browser saves it as a PDF. No PDF library, and the backend still never returns words.

## Decisions settled before coding

| Topic | Decision | Why |
| --- | --- | --- |
| Run states | Draft → Calculated → Approved → **Paid**. Paid is final. | Payment is a real step with a date; payroll and accounting both need it. |
| Correction run (ADR-0011) | A `payroll_run` of kind `CORRECTION`, numbered 1, 2... per period, linked to the run it corrects. Same lifecycle as a regular run. | One model, one lifecycle, one history. |
| What can be corrected | **Monthly inputs only** (bonus, overtime, unpaid absence, reimbursement, advance), for the employees chosen. Salary, family and dates are not corrected in Phase 3. | It covers the most common mistake and keeps the rule simple. Retro pay for salary changes is a later phase. |
| When | Only when the period's regular run is Approved or Paid. One open correction per period at a time. A new correction compares with the latest approved version. | No overlapping fixes; each version has one clear "before". |
| What is copied | At opening, each chosen employee's current inputs for the period (from the latest approved version) are copied into the correction. | HR edits a copy; the approved inputs stay frozen. |
| Recalculation | Same pure engine, the period's rule version, salary segments from the salary rows, family situation **stored on the original payslip**, corrected inputs. | A correction must use the data of that month, not today's family situation. |
| Family snapshot | Every payslip stores the family situation it used (`marital_status`, `children`). A migration fills it for existing payslips from their stored IRPP inputs, or from the employee if those don't have it. | Needed for the rule above. Additive only. |
| Difference | Each line's difference = new version − previous version, read from stored lines, never recalculated. Net difference is what is paid. | "Why?" stays read-only. |
| No change | If every net difference is 0.000, calculation is refused with `CORRECTION_NO_CHANGE`. | An empty correction is a mistake. |
| Negative difference | Allowed. It is shown as "to recover", is **not** in the bank file, and recovering it is out of scope for Phase 3 (HR handles it outside Paylens). | Overpayments happen; recovering them has legal limits that belong to a later phase. |
| Reason | Required, 3 to 200 characters, stored on the correction run. Seen by payroll and HR only, never by employees (it can name other people). Employees see a generated line from codes ("bonus 500.000 → 700.000"). | Privacy. |
| Bank file (ADR-0012) | A plain, documented CSV: `;` separator, UTF-8 without BOM, CRLF. Header, one line per transfer, trailer. Only positive amounts. Every included employee must have a valid RIB, else `RIB_MISSING` with their ids. | Each Tunisian bank has its own bulk-transfer format; a neutral, documented file is honest and easy to map to one bank later. |
| RIB (ADR-0012) | 20 digits: bank 2, branch 3, account 13, key 2. Key = 97 − ((first 18 digits × 100) mod 97), on 2 digits. Checked on save. | Catches typos before money goes to the wrong account. |
| Transfers stored | Writing the file stores one `payment_transfer` row per line (employee, RIB used, amount). Writing it again before payment replaces them. | Audit: which account was paid, even if the RIB changes later. |
| Payment date | Required; not before the approval date, not after today. Marking paid needs a file written first. | A payment needs proof and a real date. |
| Company | One `company` row, seeded: name, address, CNSS employer number, tax ID, RIB. No screen in Phase 3. | The PDF and the bank file need it; the Company screen stays "later phase". |
| Job title | `employee.job_title`, free text as HR types it (French in the seed), shown as is in every language. | The Code du travail asks for the job on the payslip; job titles are data, not labels. |
| PDF (ADR-0013) | A print page in the frontend (`@media print`, A4, Readex Pro), filled by one document endpoint with stored data. "Download PDF" opens it and calls `window.print()`; the page title is `paylens-payslip-2027-01-0042` (plus `-c1` for a correction) so the saved file gets a good name. | Arabic shaping and RTL work for free, the frontend keeps owning the words, no library. Trade-off: no batch PDFs for HR yet (Next list). |
| "What changed" and "compared with last month" | Use the latest approved version of each month. | After a correction, comparisons must use the corrected numbers. |

**Sources to cite in the README and ADRs**

- Payslip mentions (employer and CNSS number, job, period and days, each element of pay, gross, each deduction, net, payment date): Code du travail, articles 139 to 149, summarised by [WageIndicator Tunisia](https://wageindicator.org/fr-tn/travail-en-tunisie/droit-du-travail/travail-et-salaires).
- RIB structure and key: worked example in [TNRIB](https://cdn.jsdelivr.net/gh/mczen-technologies/tnrib@master/README.md): `07 040 0058101111296 53`, where 97 − (070400058101111296 × 100 mod 97) = 53, and the IBAN `TN59 0704 0005 8101 1112 9653` checks out.
- Rates and rules: unchanged from Phase 2 (rule version 2027.1).

**Still to confirm** (they don't block coding): the exact bulk-transfer format of the bank the company will use; the legal limit on recovering an overpayment from later salaries; whether the employee's CNSS number must also appear on the payslip (it isn't in the legal list above, so Phase 3 leaves it out).

## Story data

The 7 employees, as seeded at the end of Phase 2, with the two new fields. RIBs are fictional (bank code 99) but have valid keys.

| No. | Employee | Job title (as typed) | RIB | January 2027 net |
| --- | --- | --- | --- | ---: |
| 0008 | Hichem Jaziri | Responsable financier | 99 123 0004120080158 56 | 3,556.950 |
| 0017 | Youssef Gharbi | Ingénieur commercial | 99 045 0002630170724 95 | 2,299.630 |
| 0023 | Walid Chaabane | Chef de dépôt | 99 210 0008840230391 38 | 757.939 |
| 0031 | Sarra Mejri | Chargée clientèle | 99 123 0005570310866 44 | 1,328.518 |
| 0042 | Amira Ben Salah | Comptable | 99 045 0004213370042 60 | 2,447.226 |
| 0055 | Nour Ayari | Réceptionniste (temps partiel) | 99 210 0001190550613 74 | 406.440 |
| 0061 | Mehdi Karoui | Développeur logiciel | **missing** (demo: 99 123 0003310610277 52) | 1,963.495 |
| | **Total** | | | **12,760.198** |

**Company (seeded):** Medina Co. SARL, Rue Hédi Zarrouk, 2026 Sidi Bou Said. CNSS employer no. 0123456-78. Tax ID 1234567/A/M/000. RIB 99 123 0007100420260 49.

**Demo seed for Phase 3:** October, November and December 2026 approved and paid (on the 30th or 31st). January 2027 approved on 28 January at 10:20 by Leila, **not paid**, with the 5 Phase 2 inputs. Mehdi has no RIB. No corrections.

Typo for the demo: `99123000331061027725` (key 25 instead of 52) must be refused with `RIB_KEY_INVALID`.

## Reference tests

All under rule version 2027.1, January 2027. All Phase 1 and 2 cases stay as they are. Every number below was checked with a script that reproduces the Phase 2 engine to the millime.

**Corrections** (previous = latest approved version of that employee's January payslip):

| Case | Change | Previous net | New gross | New CNSS | New IRPP | New CSS | New net | Net difference | Employer cost difference |
| --- | --- | ---: | ---: | ---: | ---: | ---: | ---: | ---: | ---: |
| Amira | Bonus 500.000 → 700.000 | 2,447.226 | 3,700.000 | 358.160 | 743.641 | 31.752 | 2,566.447 | +119.221 | +234.140 |
| Youssef | Overtime 10 h → 16 h (overtime 403.846) | 2,299.630 | 3,403.846 | 329.492 | 655.370 | 29.077 | 2,389.907 | +90.277 | +177.294 |
| **Correction 1** | Amira + Youssef | | | | | | | **+209.498** | **+411.434** |
| Sarra (negative) | Absence 2 → 3 days | 1,328.518 | 1,636.538 | 158.417 | 185.574 | 13.256 | 1,279.291 | −49.227, to recover, not in the file | −83.300 |
| Youssef, correction 2 | Overtime 16 h → 20 h, after correction 1 | 2,389.907 | 3,504.808 | 339.265 | 685.462 | 29.989 | 2,450.092 | +60.185 | +118.196 |
| Same values | Overtime 10 h → 10 h | | | | | | | `CORRECTION_NO_CHANGE` | |

Amira's IRPP on the corrected payslip: 535.001 on her salary + 208.640 on her bonus, taxed once.

**January totals:** the original run stays at net 12,760.198 and employer cost 21,039.101 forever. After correction 1, January's latest versions add up to net **12,969.696** and employer cost **21,450.535**.

**Bank files:** January (regular): 7 transfers, total 12,760.198, amounts as in the story table. Correction 1: 2 transfers (Amira 119.221, Youssef 90.277), total 209.498. With Mehdi's RIB missing: refused with `RIB_MISSING` and Mehdi's id.

**RIB:** `99123000331061027752` valid. `99123000331061027725` → `RIB_KEY_INVALID`. `9912300033106102775` (19 digits) or any letter → `RIB_FORMAT_INVALID`. Spaces typed by the user are removed before checking.

## Bank transfer file (ADR-0012)

File name `paylens-2027-01-transfers.csv` (regular) or `paylens-2027-01-c1-transfers.csv` (correction 1). UTF-8 without BOM, CRLF, `;` separator, no quotes. Amounts with a dot and 3 decimals.

```
H;PAYLENS;2027-01;R;99123000710042026049;7;12760.198
D;0008;HICHEM JAZIRI;99123000412008015856;3556.950;SALAIRE 2027-01
D;0017;YOUSSEF GHARBI;99045000263017072495;2299.630;SALAIRE 2027-01
...
T;7;12760.198
```

- `H`: period, run (`R` for regular, `C1`, `C2`... for corrections), company RIB, number of transfers, total.
- `D`: employee number, name in capitals without accents (max 35 characters), RIB, amount, label (`SALAIRE 2027-01`, or `RAPPEL SALAIRE 2027-01 C1` for a correction).
- `T`: number of transfers and total again, as a control.
- Lines in employee-number order. Only amounts above 0.000.

## Data model

All additive, in new migrations. Amounts `NUMERIC(15,3)`.

| Change | Main columns | Notes |
| --- | --- | --- |
| New table `company` | name, address, cnss_employer_no, tax_id, rib | One row, seeded. |
| `employee` | + `job_title` (80), + `rib` (char 20) | Both nullable. RIB checked on save. |
| `payroll_run` | + `kind` (`REGULAR`, `CORRECTION`, default `REGULAR`), + `correction_no`, + `corrects_run_id`, + `reason`, + `paid_on`, + `paid_by`, + `paid_at`; status adds `PAID` | Replace the one-run-per-period unique key with: one `REGULAR` run per period, and unique (period, correction_no). |
| New table `correction_employee` | run_id, employee_id | The employees in a correction. |
| New table `correction_input` | run_id, employee_id, item_code, value, entered_by, entered_at | Unique (run_id, employee_id, item_code). Same validation as `pay_input`. |
| `payslip` | + `version` (0 = original, n = correction n), + `replaces_payslip_id`, + `marital_status`, + `children` | Family filled for existing payslips by migration. |
| New table `payment_transfer` | run_id, employee_id, rib, amount | Written with the file; frozen once the run is paid. |
| `run_event.type` | + `PAYMENT_FILE_CREATED`, `PAID`, `CORRECTION_OPENED`, `CORRECTION_INPUTS_CHANGED` | Correction events also show in the period's history. |

## API

Same rules as before: codes, not sentences; amounts as 3-decimal strings; role checked on the server.

| Method and path | Role | Story | Screen |
| --- | --- | --- | --- |
| `PUT /api/employees/{id}/bank-account` | HR | US-17 | Employee |
| `PUT /api/employees/{id}` (changed: `jobTitle`) | HR | US-17 | Employee, Add employee |
| `GET /api/runs/{period}/payment` | Payroll | US-18 | Run, Pay panel |
| `GET /api/runs/{period}/payment/file` | Payroll | US-18 | Run, step 1 Bank file |
| `POST /api/runs/{period}/payment` `{ paidOn }` | Payroll | US-18 | Run, step 2 Payment date |
| `POST /api/runs/{period}/corrections` `{ reason, employeeIds }` | Payroll | US-19 | Correction, step 1 |
| `GET /api/runs/{period}/corrections/{no}` | Payroll | US-19, US-21 | Correction |
| `PUT` and `DELETE /api/runs/{period}/corrections/{no}/inputs/{employeeId}/{itemCode}` | HR | US-20 | Monthly inputs |
| `POST /api/runs/{period}/corrections/{no}/calculate` | Payroll | US-21 | Correction, step 2 |
| `POST /api/runs/{period}/corrections/{no}/approve` | Payroll | US-21 | Correction, step 3 |
| `GET`, `GET .../file`, `POST /api/runs/{period}/corrections/{no}/payment` | Payroll | US-21 | Correction, pay |
| `GET /api/periods/{period}/inputs` (changed: adds the open correction, its employees and their inputs) | HR, Payroll | US-20 | Monthly inputs |
| `GET /api/runs` and `GET /api/runs/{period}/events` (changed: payment and corrections) | Payroll | US-18, US-21 | Runs, History |
| `GET /api/me/payslips` and `GET /api/me/payslips/{period}?version=` (changed: versions, differences, payment dates) | Employee | US-22 | Home, Payslip |
| `GET /api/me/payslips/{period}/document?version=` | Employee | US-23 | Payslip PDF |

**New error codes:** `RIB_FORMAT_INVALID`, `RIB_KEY_INVALID`, `RIB_MISSING`, `RUN_NOT_APPROVED`, `RUN_ALREADY_PAID`, `PAYMENT_FILE_REQUIRED`, `PAYMENT_DATE_INVALID`, `CORRECTION_ALREADY_OPEN`, `CORRECTION_REASON_REQUIRED`, `EMPLOYEE_NOT_IN_RUN`, `EMPLOYEE_NOT_IN_CORRECTION`, `CORRECTION_LOCKED`, `CORRECTION_NO_CHANGE`. Existing codes (`NEGATIVE_NET`, `INPUT_VALUE_INVALID`, `INPUT_PERIOD_LOCKED`) keep their meaning.

## Screens

PR 1 builds these on fixtures, copying `docs/design/prototype/phase3/`. Labels in all three languages; Rami reviews the Arabic and French before the final merge.

1. **Employee (changed, HR), `P3HrEmployee`.** Person adds "Job title". Section 3 becomes "Salary and payment" with "Bank account (RIB)": an input and Save when missing, the RIB in groups (`99 123 0003310610277 52`) with "Change" when saved. When the RIB is missing, one attention line above the card and section 3's number in the attention style. The Add employee wizard gets "Job title" in step 1 and "Bank account (RIB)" in step 3 (optional).
2. **Monthly inputs (changed, HR), `P3MonthlyInputs`.** When a correction is open for the period: the small title is "Monthly inputs · January 2027", the big text is "Correction 1", one lavender line explains it, the employees in the correction can be edited (value only), everyone else is greyed and read-only, and a changed value shows "was 500.000" next to it. EN, FR and AR.
3. **Payroll run (changed, Payroll), `P3Run`.** After approval, the 3 arches stay done and a "Pay January" card appears with two small arch tabs: **1 Bank file** (number of transfers, total, company account, Download bank file; a line confirms the download) and **2 Payment date** (date, Mark as paid). If a RIB is missing, an attention line names the employee and the download button is hidden. Paid: the door turns dark blue and says Paid; the card says the date; "Found a mistake in January?" with "Open a correction".
4. **Correction (new, Payroll), `P3Correction`, `/payroll/runs/2027-01/corrections/1`.** Same layout as the run, door included. Steps **1 Choose** (reason, employee pills, Open correction; then a line waiting for HR with "Inputs changed by HR: 2 of 2"), **2 Calculate** (big +209.498, one line per employee with the change in words and the difference, employer cost; refusal line for `CORRECTION_NO_CHANGE`), **3 Approve**, then the pay card (download, date, Mark as paid). A negative difference shows in the list as "to recover".
5. **Payroll runs (changed), `P3Runs`.** Pills say "Paid 31 Jan" or "Approved · not paid". A correction is an indented row under its month: "Correction 1 · bonus, overtime", its pill and its difference (+209.498). The words after "Correction 1 ·" come from the item codes changed.
6. **History (changed), `P3History`.** The period's events and its corrections' events in one timeline, newest first. Approved and Paid use the solid marker.
7. **Payslip (changed, Employee), `P3Payslip`.** When the month has versions: a "Version" switch (Corrected 4 Feb, Original 28 Jan) under the title. The lavender line explains the correction with codes turned into words and the paid date of the difference. The detail lines add "Was 500.000 on the original payslip" with the difference. The door shows the paid dates ("Paid 31 Jan + 5 Feb"). "Download PDF" at the bottom right, next to the rule line. Home: the month row shows the latest net and "corrected 4 Feb".
8. **Payslip PDF (new, Employee), `P3PayslipPrint`, `/payslips/2027-01/print?version=1`.** A4 sheet: Paylens and title (*Payslip*, *Bulletin de paie*, *كشف الأجر*), period, correction line; employer block (name, address, CNSS employer no., tax ID) and employee block (name, number, job title, family, period and days paid); the table *Item, Base, Rate, Earnings, Deductions* with gross in bold and a total row; "Net to pay" boxed; "Paid by your employer" (CNSS employer share, employer cost); "Payment" (bank transfer, RIB ending 4260, each payment date and amount); footer (what it replaces, rule version, calculated date). The toolbar (Back, version switch, language, "Print or save as PDF") never prints.

## Stories and acceptance criteria

1. **US-17 Record bank details and job title.** As HR, I record an employee's job title and RIB.
   - A RIB with a wrong key is refused (`RIB_KEY_INVALID`); one that isn't 20 digits is refused (`RIB_FORMAT_INVALID`); spaces are ignored.
   - Payroll sees only the last 4 digits of a RIB; HR sees all of it.
   - Changing a RIB after a bank file was written doesn't change that file's stored transfers.
2. **US-18 Pay a run.** As the payroll admin, I write the bank file of an approved run and record the payment date.
   - January's file has 7 transfers, total 12,760.198, header and trailer as in the appendix, names without accents.
   - With Mehdi's RIB missing, the file is refused with `RIB_MISSING` naming him.
   - Marking paid without a file is refused (`PAYMENT_FILE_REQUIRED`); a date before the approval or in the future is refused (`PAYMENT_DATE_INVALID`); paying twice is refused (`RUN_ALREADY_PAID`).
   - After payment, employees see "Paid 31 January" on their payslip, and the history shows the file and the payment.
3. **US-19 Open a correction.** As the payroll admin, I open a correction for an approved month and choose the employees.
   - Refused if the month isn't approved (`RUN_NOT_APPROVED`), if a correction is already open (`CORRECTION_ALREADY_OPEN`), without a reason (`CORRECTION_REASON_REQUIRED`), or for an employee without a payslip that month (`EMPLOYEE_NOT_IN_RUN`).
   - The chosen employees' current inputs are copied; the approved inputs, payslips and run are unchanged (test compares them before and after).
   - HR can't open a correction (forbidden).
4. **US-20 Correct the inputs.** As HR, I change the inputs of the employees in the open correction.
   - Only those employees can be changed (`EMPLOYEE_NOT_IN_CORRECTION`); after approval, every change is refused (`CORRECTION_LOCKED`); the Phase 2 value rules apply (`INPUT_VALUE_INVALID`).
   - Changing an input of a calculated correction sends it back to draft and writes `CORRECTION_INPUTS_CHANGED`.
   - The regular January inputs stay locked (`INPUT_PERIOD_LOCKED`, unchanged from Phase 2).
5. **US-21 Calculate, approve and pay a correction.** As the payroll admin, I calculate the correction, approve it and pay the difference.
   - Every row of the corrections table matches to the millime, including correction 2 and the negative case.
   - Correction 1 totals +209.498 net and +411.434 employer cost; its file has 2 transfers, total 209.498; a negative difference is not in the file.
   - Same values are refused with `CORRECTION_NO_CHANGE`; a negative net to pay is still refused with `NEGATIVE_NET`.
   - The original run still totals 12,760.198, its payslips and file are untouched, and January's latest versions add up to 12,969.696.
6. **US-22 Read a corrected payslip.** As an employee, I see the corrected version of my month by default and can open the original.
   - Amira's January shows 2,566.447 and "Corrected on 4 February"; the original shows 2,447.226. Differences are read from stored lines, never recalculated.
   - A correction is invisible to employees until it is approved; the reason is never shown to them.
   - February's "compared with last month" uses January's latest version.
7. **US-23 Download my payslip as a PDF.** As an employee, I save my payslip as an official A4 document in my language.
   - The document shows every legal mention listed in the appendix, the stored lines, the payment dates, and only the last 4 digits of my RIB.
   - It works in EN, FR and AR (RTL), for the original and for each correction.
   - Asking for another employee's document, or a version that doesn't exist, gives "not found".

## Build order

10 rows. Each is a branch from the latest `release/phase-3` of the repo it touches, merged back into `release/phase-3` when green. Each leaves the app working.

| # | Branch | Delivers | Key tests |
| --- | --- | --- | --- |
| 1 | `feature/phase-3-prototype` | The 8 screens on fixtures in 3 languages, copied from the prototypes; `docs/PHASE_3_PLAN.md` | Screens render in EN, FR, AR; no Phase 1 or 2 screen changes except the ones listed |
| 2 | `feature/us-17-bank-details` | `company` table and seed; job title and RIB; RIB check; Employee screen and Add employee live; demo seed RIBs (Mehdi missing) | US-17 criteria; RIB cases |
| 3 | `feature/run-versions` | Run kind and correction columns, payslip version and family snapshot, new unique keys; no visible change | All Phase 1 and 2 tests unchanged; family filled for existing payslips |
| 4 | `feature/us-18-pay-a-run` | `PAID` state, payment endpoints, bank file, `payment_transfer`; Run pay card, Runs pills, payslip paid date live; demo seed: January approved, not paid | US-18 criteria; January file byte for byte |
| 5 | `feature/us-19-open-correction` | Open a correction, copy inputs, history event; Correction step 1 live | US-19 criteria; approved data unchanged |
| 6 | `feature/us-20-correction-inputs` | Correction inputs API; Monthly inputs correction mode live | US-20 criteria |
| 7 | `feature/us-21-calculate-correction` | Calculate, approve and pay a correction; differences; Correction steps 2 and 3, Runs and History live | Every corrections row; totals; original untouched |
| 8 | `feature/us-22-corrected-payslip` | Versions in the payslip API; Payslip version switch and Home live; "compared with last month" on latest version | US-22 criteria |
| 9 | `feature/us-23-payslip-pdf` | Document endpoint; print page; Download PDF live | US-23 criteria; another employee's document is not found |
| 10 | `release/phase-3-docs` | README, ADR-0011 to 0013, DEMO, REPORT, TESTING; final PRs into `main` | The demo runs on a fresh `docker compose up` |

## Out of scope for Phase 3

Each of these is a later phase, not a forgotten detail: correcting salary, family, hire or leaving dates after approval (retro pay); recovering an overpayment; cancelling a payment; a specific bank's file format or sending the file to a bank; batch PDFs for HR; emailing payslips; CNSS declarations, the monthly tax withholding statement and the payroll journal (Phase 4); the Company settings screen; editing rule versions.

## Definition of done, per row

The acceptance criteria pass as automated tests, all Phase 1 and 2 tests still pass, the screen works in EN, FR and AR (RTL) and matches its prototype, the full checks are green before the merge into `release/phase-3`, and the README or an ADR is updated when a decision changed.
