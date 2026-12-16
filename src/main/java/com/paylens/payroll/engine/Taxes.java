package com.paylens.payroll.engine;

import com.paylens.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;

/**
 * IRPP and CSS for one month (ADR-0009). The salary is taxed as if paid every month; one-off
 * amounts are taxed once, at the marginal rate: tax(regular + one-off) − tax(regular). With no
 * one-off this is exactly Phase 1.
 */
record Taxes(AnnualTax regular, AnnualTax total, Money irpp, Money css, RuleVersion rules) {

    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);

    static Taxes of(Money base, Money oneOff, EmployeeMonth month, RuleVersion rules) {
        BigDecimal keep = BigDecimal.ONE.subtract(rules.cnssEmployeeRate());
        BigDecimal regularAfterCnss = base.amount().multiply(keep).multiply(MONTHS);
        BigDecimal oneOffAfterCnss = oneOff.amount().multiply(keep);
        AnnualTax regular = AnnualTax.of(regularAfterCnss, month, rules);
        AnnualTax total = AnnualTax.of(regularAfterCnss.add(oneOffAfterCnss), month, rules);
        BigDecimal once = total.irpp().subtract(regular.irpp());
        Money irpp = Money.of(monthly(regular.irpp()).add(once));
        return new Taxes(regular, total, irpp, css(regular, total, rules), rules);
    }

    private static Money css(AnnualTax regular, AnnualTax total, RuleVersion rules) {
        if (total.taxable().compareTo(rules.cssThreshold()) <= 0) {
            return Money.ZERO;
        }
        BigDecimal once = total.taxable().subtract(regular.taxable());
        return Money.of(monthly(regular.taxable()).add(once).multiply(rules.cssRate()));
    }

    private static BigDecimal monthly(BigDecimal annual) {
        return annual.divide(MONTHS, MathContext.DECIMAL128);
    }

    private boolean hasOneOff() {
        return total.taxable().compareTo(regular.taxable()) != 0;
    }

    /** With a one-off, also the two parts, which add up to the line: "535.001 + 149.028". */
    Map<String, Object> irppInputs(List<PayInput> inputs) {
        Map<String, Object> m = new TreeMap<>(regular.inputs());
        if (hasOneOff()) {
            Money regularTax = PayrollEngine.perMonth(regular.irpp());
            m.put("regularTax", regularTax.amount());
            m.put("oneOffTax", irpp.minus(regularTax).amount());
            m.put("totalTaxable", total.taxable());
            m.put("totalTax", total.irpp());
            m.put(
                    "oneOffItems",
                    inputs.stream()
                            .filter(i -> i.item().changesGross())
                            .map(i -> i.item().name())
                            .toList());
        }
        return m;
    }

    Map<String, Object> cssInputs() {
        Map<String, Object> m = new TreeMap<>();
        m.put("annualTaxable", regular.taxable());
        m.put("rate", rules.cssRate());
        m.put("threshold", rules.cssThreshold());
        if (hasOneOff()) {
            m.put("totalTaxable", total.taxable());
        }
        return m;
    }
}
