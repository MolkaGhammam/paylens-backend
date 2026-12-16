package com.paylens.payroll.engine;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/** Every rate, amount and bracket the engine uses, as stored for one rule version. */
public record RuleVersion(
        String version,
        LocalDate validFrom,
        LocalDate validTo,
        BigDecimal cnssEmployeeRate,
        BigDecimal cnssEmployerRate,
        BigDecimal proExpensesRate,
        BigDecimal proExpensesCap,
        BigDecimal headOfHousehold,
        BigDecimal child,
        int childMax,
        BigDecimal cssRate,
        BigDecimal cssThreshold,
        BigDecimal hoursPerMonth,
        BigDecimal overtimePremium,
        BigDecimal daysPerMonth,
        List<IrppBracket> brackets) {

    public RuleVersion {
        brackets = List.copyOf(brackets);
    }
}
