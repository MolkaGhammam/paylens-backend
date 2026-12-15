# ADR 0002: Money has three decimals and is never a float

Status: accepted, 10 December 2026

## Context

The Tunisian dinar is divided into 1,000 millimes, so a payslip amount is written with three decimals: 290.400, not 290.40. Floating-point numbers cannot hold decimal money exactly, and a payroll that is off by one millime cannot be trusted.

## Decision

- In Java, money is `Money`, which holds a `BigDecimal` with scale 3 and the currency TND. There are no `float` or `double` values for money anywhere.
- In PostgreSQL, amounts are `NUMERIC(15,3)`, and a `currency` column sits next to every amount column.
- Over the API, amounts are decimal strings (`"2161.884"`), never JSON numbers, so no client can lose a millime by parsing.
- In the browser, amounts are only formatted, never calculated. `formatMoney` always shows exactly three decimals (see ADR 0006).
- One exception, on purpose and labelled: in Phase 0 the "add an employee" screen shows a live net estimate. It lives in `frontend/src/estimate/estimateNet.ts`, works in whole millimes, is tested against the three worked examples in the plan, and is replaced by an API call in Phase 1.

## Consequences

- A value that is not scale 3 cannot be created: `Money` normalises on construction.
- Every layer agrees on the same precision, so values round-trip from database to screen unchanged.
- Rounding is a separate decision (ADR 0003).

## Alternatives considered

- Store integer millimes: exact, but easy to misread in SQL and in JSON, and it hides the decimal point people expect.
- `NUMERIC` without a scale: allows stray precision to creep in.
