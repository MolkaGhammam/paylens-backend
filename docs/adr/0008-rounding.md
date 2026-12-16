# ADR 0008: Round each payslip line once, half up, to the millime

Status: accepted. Supersedes [ADR 0003](0003-rounding.md).

## Context

ADR 0003 set a provisional rule: `Money` is the only class that rounds, half up, to the millime. It left three questions open:

1. Is each line rounded on its own, or only the final amounts?
2. Is the yearly tax rounded before it is divided by 12?
3. Is any line rounded to the dinar?

Phase 1 built the engine and tested it against the reference payslips of the plan. Those numbers settle the questions for Paylens.

## Decision

- **Full precision until the line is final.** The engine calculates with `BigDecimal` at full precision. Intermediate values are never rounded: yearly income after CNSS, professional expenses, taxable income, the tax of each bracket and the yearly tax.
- **Each line is rounded once.** Each payslip line is rounded once, when it becomes an amount, to the millime (3 decimals), `HALF_UP`:
  - `CNSS_EMPLOYEE` = r(gross × rate)
  - `IRPP` = r(yearly tax ÷ 12)
  - `CSS` = r(yearly taxable × rate ÷ 12)
  - `CNSS_EMPLOYER` = r(gross × rate)
- **Net and employer cost come from rounded lines.** Net = gross − the rounded deductions; employer cost = gross + the rounded employer CNSS. Run totals are sums of rounded payslips.
- **No line is rounded to the dinar.**
- **Only `Money` rounds.** No other class calls `setScale` or a rounding mode on money; `MoneyTest` pins the behaviour.
- **Inputs are stored unrounded.** The inputs stored with each line keep their full precision as exact decimal strings ("30515.200000"). "Why?" shows them to 3 decimals, as display only. The stored line amounts are what the employee is paid.

## Why

This rule reproduces every reference number in the plan exactly:

| Payslip | Result |
| --- | --- |
| Amira, November | net 2,161.884 |
| Amira, October | net 2,037.628 |
| Head of household with 2 children | 2,175.843 |
| Low salary case | 406.440 |
| December run | total net 11,419.432 |

**Worked example (Amira, November).** CNSS is 3,000.000 × 9.68% = 290.400. The yearly tax is 6,420.016, so IRPP is 6,420.016 ÷ 12 = 535.00133…, which becomes 535.001. CSS is 30,515.200 × 0.5% ÷ 12 = 12.7146…, which becomes 12.715.

Rounding the yearly tax first would give the same result here. Rounding the yearly tax to the dinar would not: it moves IRPP by up to 0.042 a month.

## Consequences

- If CNSS or the tax administration require a different rule, only `Money`, the engine and this ADR change, and the reference tests show what moved.
- The browser never rounds money. Its one exception is the labelled net estimate in Add employee, which follows the same rule in millimes.
