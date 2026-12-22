# ADR 0013: The payslip PDF is a print page

Status: accepted.

## Context

The official payslip must be a document an employee can keep. It must show the mentions the Code du travail asks for (articles 139 to 149, summarised by [WageIndicator Tunisia](https://wageindicator.org/fr-tn/travail-en-tunisie/droit-du-travail/travail-et-salaires)): employer and CNSS number, job, period and days, each element of pay, gross, each deduction, net and payment date. It must work in Arabic, right to left.

## Decision

- **One endpoint returns the stored data** (`GET /api/me/payslips/{period}/document?version=`): codes and numbers, no sentences.
- **The frontend draws an A4 print page** (`/me/payslips/:period/print?version=`, `@media print`, Readex Pro) in the user's language. "Download PDF" opens it with `print=1`, which calls `window.print()` once.
- **The page title is the file name** (`paylens-payslip-2027-01-0042`, plus `-c1` for a correction), so the saved file is named well.
- **Versions come oldest first**, only paid payments are listed, and only the last 4 digits of the RIB.

## Why

The browser already shapes Arabic and handles RTL, the frontend keeps owning every word, and no PDF library is added.

## Consequences

- No batch PDFs for HR yet.
- The saved PDF depends on the browser's print engine.
