package com.paylens.payroll.engine;

import static com.paylens.payroll.engine.LineCode.BASE_SALARY;
import static com.paylens.payroll.engine.LineCode.CNSS_EMPLOYEE;
import static com.paylens.payroll.engine.LineCode.CNSS_EMPLOYER;
import static com.paylens.payroll.engine.LineCode.CSS;
import static com.paylens.payroll.engine.LineCode.EMPLOYER_COST;
import static com.paylens.payroll.engine.LineCode.IRPP;
import static com.paylens.payroll.engine.LineCode.NET_PAY;

import com.paylens.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Turns one employee's month and a rule version into payslip lines. Pure: no Spring, no database.
 * Each line is rounded once, by {@link Money}; everything before that keeps full precision.
 */
public final class PayrollEngine {

    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);

    private PayrollEngine() {}

    public static Payslip calculate(EmployeeMonth month, RuleVersion rules) {
        Money gross = base(month);
        Money cnss = gross.times(rules.cnssEmployeeRate());
        AnnualTax tax = AnnualTax.of(gross.minus(cnss).amount(), month, rules);
        Money irpp = perMonth(tax.irpp());
        Money css = css(tax.taxable(), rules);
        Money net = gross.minus(cnss).minus(irpp).minus(css);
        Money cnssEmployer = gross.times(rules.cnssEmployerRate());
        Money employerCost = gross.plus(cnssEmployer);
        List<PayslipLine> lines =
                List.of(
                        new PayslipLine(BASE_SALARY, gross, baseInputs(month)),
                        new PayslipLine(
                                CNSS_EMPLOYEE, cnss, rated(gross, rules.cnssEmployeeRate())),
                        new PayslipLine(IRPP, irpp, tax.inputs()),
                        new PayslipLine(CSS, css, cssInputs(tax.taxable(), rules)),
                        new PayslipLine(NET_PAY, net, Map.of()),
                        new PayslipLine(
                                CNSS_EMPLOYER,
                                cnssEmployer,
                                rated(gross, rules.cnssEmployerRate())),
                        new PayslipLine(EMPLOYER_COST, employerCost, Map.of()));
        return new Payslip(rules.version(), gross, net, employerCost, lines);
    }

    /** Each segment pays its salary for its days; the sum is rounded once. */
    private static Money base(EmployeeMonth month) {
        BigDecimal paid =
                month.segments().stream()
                        .map(s -> s.salary().amount().multiply(BigDecimal.valueOf(s.days())))
                        .reduce(BigDecimal.ZERO, BigDecimal::add);
        return Money.of(
                paid.divide(BigDecimal.valueOf(month.daysInMonth()), MathContext.DECIMAL128));
    }

    private static Map<String, Object> baseInputs(EmployeeMonth month) {
        return Map.of(
                "segments",
                month.segments().stream().map(PayrollEngine::segmentInputs).toList(),
                "daysInMonth",
                month.daysInMonth());
    }

    private static Map<String, Object> segmentInputs(Segment s) {
        Map<String, Object> m = new LinkedHashMap<>();
        if (s.from() != null) {
            m.put("from", s.from().toString());
            m.put("to", s.to().toString());
        }
        m.put("salary", s.salary().amount());
        m.put("days", s.days());
        return m;
    }

    private static Money css(BigDecimal annualTaxable, RuleVersion rules) {
        if (annualTaxable.compareTo(rules.cssThreshold()) <= 0) {
            return Money.ZERO;
        }
        return perMonth(annualTaxable.multiply(rules.cssRate()));
    }

    private static Money perMonth(BigDecimal annual) {
        return Money.of(annual.divide(MONTHS, MathContext.DECIMAL128));
    }

    private static Map<String, Object> rated(Money base, BigDecimal rate) {
        return Map.of("base", base.amount(), "rate", rate);
    }

    private static Map<String, Object> cssInputs(BigDecimal annualTaxable, RuleVersion rules) {
        return Map.of(
                "annualTaxable", annualTaxable,
                "rate", rules.cssRate(),
                "threshold", rules.cssThreshold());
    }
}
