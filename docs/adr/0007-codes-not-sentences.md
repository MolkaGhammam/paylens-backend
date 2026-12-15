# ADR 0007: The API returns codes, not sentences

Status: accepted, 10 December 2026

## Context

The same payslip is read in three languages. If the server builds sentences, each one is fixed in a single language, translators must edit Java, and rule names cannot be reused by other screens.

## Decision

The backend returns data and codes. The frontend turns codes into words in the reader's language.

- `GET /api/hello` returns `{ "companyName": "...", "currency": "TND", "messageCode": "HELLO" }`. The frontend shows the text for `api.HELLO` in the current language.
- A payslip line is a code (`GROSS`, `CNSS_EMPLOYEE`, `TAXES`) with an amount string. A "Why?" row is a code (`CNSS_CALC`) with its inputs (base `3000.000`, rate `9.68`), not a finished sentence.
- Statuses are codes (`READY`, `FAMILY_MISSING`, `DRAFT`, `APPROVED`); errors will be codes with fields, so validation messages appear in the user's language.
- Dates are ISO text (`2026-11-26T11:30:00`) and periods are `2026-11`; the frontend formats them.

The Phase 0 screens read typed fixtures in `frontend/src/fixtures/` shaped exactly like these future responses, so Phase 1 only swaps the data source.

## Consequences

- A new code needs three translations; the locale test catches a missing one.
- An explanation can be stored as codes and inputs at calculation time and shown in any language later (US-07), without recalculating.
- The API stays useful to other clients, which are free to word things their own way.

## Alternatives considered

- Server-side translated messages: ties the API to one place for words and one language per response.
- Sentence templates in the database: harder to review and to test than three JSON files.
