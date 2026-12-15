# ADR 0005: Rules are effective-dated

Status: accepted, 10 December 2026

## Context

Tax and social-security rates change by law, usually on 1 January. A payslip from March 2026 must still recalculate with the 2026 rates in 2027, and the company must be able to say which rates it used.

## Decision

Every set of rules has a version with `valid_from` and `valid_to`, in the `rule_version` table: a rule set (`TN_PAYROLL`), a version (`2026.1`), a start date, an end date that is empty while the version is still in force, and a source.

The database refuses two versions of the same rule set that overlap in time (a PostgreSQL exclusion constraint on the date range), so for any date there is at most one answer. The 2026 row (version 2026.1, 1 January to 31 December 2026) is part of the first migration. Version 2027.1 will start on 1 January 2027; the Rules screen already says so.

A calculation looks up the version in force for its pay period. The result stores the version it used, so a payslip shows "Rules 2026.1, calculated 26 Nov at 11:30, saved, never recalculated". Phase 0 holds structure and the 2026 row only; the rates engine arrives in Phase 1.

## Consequences

- Old payslips are explainable years later.
- A new year is a new row, never an edit of an old one.
- The rates themselves are sourced and dated; they are re-checked against the finance law before each year (see the plan).

## Alternatives considered

- Rates in application configuration: changing them rewrites history.
- A `current` flag instead of dates: cannot answer "what applied in March".
