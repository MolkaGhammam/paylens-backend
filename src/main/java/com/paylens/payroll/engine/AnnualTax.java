package com.paylens.payroll.engine;

import java.math.BigDecimal;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** The yearly view of one month's pay that IRPP and CSS are computed on, at full precision. */
record AnnualTax(
        BigDecimal afterCnss,
        BigDecimal professionalExpenses,
        BigDecimal familyDeduction,
        BigDecimal taxable,
        List<BracketTax> brackets) {

    record BracketTax(IrppBracket bracket, BigDecimal tax) {}

    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);

    static AnnualTax of(BigDecimal monthlyAfterCnss, EmployeeMonth month, RuleVersion rules) {
        BigDecimal afterCnss = monthlyAfterCnss.multiply(MONTHS);
        BigDecimal expenses =
                afterCnss.multiply(rules.proExpensesRate()).min(rules.proExpensesCap());
        BigDecimal family = familyDeduction(month, rules);
        BigDecimal taxable = afterCnss.subtract(expenses).subtract(family).max(BigDecimal.ZERO);
        List<BracketTax> brackets =
                rules.brackets().stream()
                        .filter(b -> b.reaches(taxable))
                        .map(b -> new BracketTax(b, b.taxOn(taxable)))
                        .toList();
        return new AnnualTax(afterCnss, expenses, family, taxable, brackets);
    }

    private static BigDecimal familyDeduction(EmployeeMonth month, RuleVersion rules) {
        BigDecimal head = month.headOfHousehold() ? rules.headOfHousehold() : BigDecimal.ZERO;
        int children = Math.min(month.children(), rules.childMax());
        return head.add(rules.child().multiply(BigDecimal.valueOf(children)));
    }

    BigDecimal irpp() {
        return brackets.stream().map(BracketTax::tax).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    Map<String, Object> inputs() {
        return Map.of(
                "annualAfterCnss", afterCnss,
                "professionalExpenses", professionalExpenses,
                "familyDeduction", familyDeduction,
                "annualTaxable", taxable,
                "annualTax", irpp(),
                "brackets", brackets.stream().map(AnnualTax::input).toList());
    }

    /** The top bracket has no upper bound, so its "to" is left out. */
    private static Map<String, Object> input(BracketTax b) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("from", b.bracket().lowerBound());
        if (b.bracket().upperBound() != null) {
            m.put("to", b.bracket().upperBound());
        }
        m.put("rate", b.bracket().rate());
        m.put("tax", b.tax());
        return m;
    }
}
