# ADR 0004: A pay period is a calendar month

Status: accepted, 10 December 2026

## Context

Everything in payroll hangs off the month it belongs to: which rules apply, which employees are active, which run is open. A loose "date" or a pair of numbers passed around invites mistakes.

## Decision

- A pay period is a calendar month written `2026-12`. In Java it is the `PayPeriod` value (year and month), which parses and validates the text, orders chronologically, knows its first and last day, and moves to the previous or next month across year ends.
- In PostgreSQL it is its own table, `pay_period`, with one row per company and month (a unique constraint on company, year and month), a status of `OPEN`, `CALCULATED` or `APPROVED`, and its total amounts as `NUMERIC(15,3)` with a currency.
- The same text is used in URLs and API paths: `/payroll/runs/2026-12`.
- The run lifecycle in Phase 1 is Draft, Calculated, Approved. Only one run per period is allowed, which the unique constraint already enforces.

## Consequences

- "Which rules applied in March last year" is answered from the period, not from a guess.
- Mid-month hires, absences and corrections are out of scope for Phase 1; the period model does not prevent adding them later.

## Alternatives considered

- Store only a date: leaves the month implicit and lets two dates in one month look like two periods.
- A numeric id in URLs: unreadable, and the month is what people actually mean.
