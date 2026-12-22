# Phase 3 report

## Goal

Phase 3 closes the payroll loop: an approved month gets **paid**, and a mistake found after approval gets **corrected without rewriting history**. The [4-minute demo](DEMO.md) runs end to end on a fresh `docker compose up`.

## What was built

| # | Story | What works now |
| --- | --- | --- |
| US-17 | Bank details | Job title and RIB on the employee. The RIB key is checked on save. Mehdi has none until HR adds it. The company has its legal details. |
| US-18 | Pay a run | An approved run is paid in two steps: write the bank file (7 transfers, 12,760.198), then record the payment date. The run becomes **Paid** and is final. Each transfer is stored. |
| US-19 | Open a correction | Payroll opens correction N on an approved or paid month with a reason and the people to correct. Their inputs are copied; the approved run is untouched. |
| US-20 | Correct the inputs | The Monthly inputs screen has a correction mode: only the chosen people can be edited, and a change sends a calculated correction back to draft. |
| US-21 | Calculate and pay a correction | New payslip versions, a difference read from stored lines (+209.498), employer cost +411.434, its own approval, bank file and payment. A negative difference is "to recover" and not in the file. |
| US-22 | Corrected payslip | The employee sees the latest version, "Corrected on 4 February", the changed lines with what they were, and the original one click away. Comparisons use the latest approved version. |
| US-23 | Payslip PDF | A print-ready A4 page with the legal mentions, in the user's language, saved as a PDF by the browser. |

## Numbers

| | |
| --- | --- |
| Pull requests | 10 rows, each a feature branch merged into `release/phase-3` in both repos, then one final pull request per repo into `main`, not merged. |
| Tests | 279 in the backend, 255 in the frontend ([TESTING.md](TESTING.md) says how to run them). Phase 1 and 2 tests pass unchanged. |
| Migrations | V19 to V24: company details, bank details, run kinds, payslip versions, payment transfers, correction inputs. |
| Reference results | January 12,760.198 paid in 7 transfers. Correction 1: +209.498 (Amira +119.221, Youssef +90.277), employer cost +411.434, 2 transfers. Amira's January net 2,566.447. Correction 2 on Youssef +60.185. Sarra −49.227 is "to recover". |

## Decisions taken during Phase 3

- **Corrections cover monthly inputs only.** Salary, family and dates are not corrected ([ADR 0011](adr/0011-correction-run.md)).
- **The bank file is neutral CSV** and the RIB key is checked ([ADR 0012](adr/0012-bank-file-and-rib.md)).
- **The PDF is a print page** ([ADR 0013](adr/0013-payslip-pdf-as-print-page.md)).
- **Today comes from the server**, and the demo sets it (`paylens.demo.today`), so payment dates are stable.
- **Paid months in the demo come from config** (`paylens.demo.paid-until`), like approved months; tests keep November approved.
- **A correction writes an event for every input change**, so the history shows what happened even if a change is later undone.
- **A corrected line shows what it was** (`was`), compared with the previous version, not the original.
- **Employee names stay in Latin script in every language**, and the correction reason is never shown to employees.
- **The company row from Phase 0 is kept** (its name is pinned by Phase 0 tests); V19 adds the legal fields.

## What is still fixture data, and why

Out of scope, as before: My details, admin Users and Company, the Welcome screen's example amount, and the live estimate in Add employee.

## Open points

- **Recovering a negative difference** ("to recover") is left to HR outside Paylens.
- **Retro pay for salary changes** and corrections of family situation or dates.
- **Batch PDFs** for HR, and a real bank's file format.
- **Arabic and French review**: the new strings (payment, corrections, the payslip document) should be read by a native speaker before the final merge.
- **Phase 2 open points** still stand (payroll-expert checks on overtime, absence days and the SMIG).

## What I learned

1. **Version, never overwrite.** Once every payslip has a version, "what was paid" and "what is right now" are both plain reads.
2. **Read the difference, do not recompute it.** Subtracting stored lines made the correction auditable and kept "Why?" read-only.
3. **Let the server own the date.** Payment dates tested against a client clock would have made the demo and the tests fragile.
