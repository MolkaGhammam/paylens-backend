package com.paylens.payroll.engine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Rule version 2026.1 as written in the V5 migration, so engine tests need no database. */
final class Rules2026 {

    private Rules2026() {}

    static RuleVersion version() {
        return new RuleVersion(
                "2026.1",
                LocalDate.of(2026, 1, 1),
                LocalDate.of(2026, 12, 31),
                d("0.0968"),
                d("0.1707"),
                d("0.10"),
                d("2000"),
                d("300"),
                d("100"),
                4,
                d("0.005"),
                d("5000"),
                List.of(
                        bracket("0", "5000", "0"),
                        bracket("5000", "10000", "0.15"),
                        bracket("10000", "20000", "0.25"),
                        bracket("20000", "30000", "0.30"),
                        bracket("30000", "40000", "0.33"),
                        bracket("40000", "50000", "0.36"),
                        bracket("50000", "70000", "0.38"),
                        new IrppBracket(d("70000"), null, d("0.40"))));
    }

    private static IrppBracket bracket(String lower, String upper, String rate) {
        return new IrppBracket(d(lower), d(upper), d(rate));
    }

    private static BigDecimal d(String value) {
        return new BigDecimal(value);
    }
}
