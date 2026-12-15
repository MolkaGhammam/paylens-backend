# ADR 0003: Rounding has one owner, and one rule

Status: provisional. The rule below must be verified against CNSS and tax administration practice before Phase 1.

## Context

Scattered rounding is the most common payroll bug: each place rounds a little differently and totals drift. Paylens needs one place that rounds, and a written rule.

## Decision

`Money` is the only class that rounds. Every operation that can produce more than three decimals (multiplying, applying a percentage, dividing) rounds once, at the end, to the millime, using **half up** (0.0005 becomes 0.001; -0.0005 becomes -0.001). Division is computed at high precision first and rounded only once.

Each payslip line is rounded as its own amount, and totals are sums of the rounded lines. For example, CNSS employee is 3,000.000 x 9.68% = 290.400; yearly income tax of 6,420.016 divided by 12 is 535.0013, which becomes 535.001; CSS of 30,515.200 x 0.5% / 12 is 12.7147, which becomes 12.715. These reproduce the worked example in the plan (net 2,161.884).

No other class may call `setScale`, `round` or a rounding mode on money. A test pins this behaviour (`MoneyTest`).

## What is not yet verified

This is a reasoned default, not a confirmed rule. Before Phase 1 builds the engine, check with CNSS guidance and tax practice:

1. Whether each line is rounded individually, or only the final amounts.
2. Whether half up is the expected mode, and whether the annual tax is rounded before dividing by 12.
3. Whether any line is rounded to the dinar rather than the millime.

If the answer differs, only `Money` and this ADR change; the rest of the code does not.

## Consequences

Changing the rule later is a one-class change with a failing test to show what moved.
