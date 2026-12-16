# ADR 0010: Base salary by segments of calendar days

Status: accepted.

## Context

In Phase 1 everyone was paid a full month on one salary. Phase 2 has a joiner, a leaver and raises that can start on any day. The base salary must follow the days employed and the salary in force on each day.

## Decision

- **A month is cut into segments.** A new segment starts on the hire date, on each salary change and ends on the leaving date or the end of the month. Each segment holds its dates, its salary and its number of calendar days.
- **Base salary = Σ salary × days ÷ days in the month, rounded once.** January has 31 days, so Walid, who leaves on 15 January, gets 2,400.000 × 15 ÷ 31 = 1,161.290.
- **Rates for overtime and absence use the first segment's salary**, with the fixed divisors of the rule version (208 hours, 26 days).
- **The segments are stored** in the base salary line's inputs, with the days in the month. The payslip shows "paid 15 of 31 days" from them.
- **The leaving date is part of the employee record.** It cannot be before the hire date (`END_DATE_BEFORE_HIRE`) and cannot land in an approved month (`END_DATE_IN_LOCKED_PERIOD`). A dated salary change follows the same rules (`SALARY_BEFORE_HIRE`, `SALARY_IN_LOCKED_PERIOD`).
- **The yearly tax uses the prorated base**, multiplied by 12.

## Why

Calendar days are simple to explain on a payslip and give the same result for every month length. Storing the segments keeps "Why?" a pure read, like every other line.

## Consequences

- A leaver's yearly IRPP is based on the prorated month, which slightly under-withholds; the year-end regularisation is a later phase.
- Whether unpaid absence should use 26 days or the days of the month is still to confirm; it is a rule version value, so changing it is data.
