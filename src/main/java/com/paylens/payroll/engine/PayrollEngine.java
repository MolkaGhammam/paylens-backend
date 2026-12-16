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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Predicate;

/**
 * Turns one employee's month and a rule version into payslip lines. Pure: no Spring, no database.
 * Each line is rounded once, by {@link Money}; everything before that keeps full precision.
 */
public final class PayrollEngine {

    private static final BigDecimal MONTHS = BigDecimal.valueOf(12);

    private PayrollEngine() {}

    public static Payslip calculate(EmployeeMonth month, RuleVersion rules) {
        Money base = base(month);
        List<PayInput> inputs =
                month.inputs().stream().sorted(Comparator.comparing(PayInput::item)).toList();
        List<PayslipLine> items = inputs.stream().map(i -> ItemLines.of(i, month, rules)).toList();
        Money oneOff = sum(items, PayItem::changesGross);
        Money gross = base.plus(oneOff);
        Money cnss = gross.times(rules.cnssEmployeeRate());
        Taxes taxes = Taxes.of(base, oneOff, month, rules);
        Money net = gross.minus(cnss).minus(taxes.irpp()).minus(taxes.css());
        net = net.plus(sum(items, item -> !item.changesGross()));
        Money cnssEmployer = gross.times(rules.cnssEmployerRate());
        Money employerCost = gross.plus(cnssEmployer);

        List<PayslipLine> lines = new ArrayList<>();
        lines.add(new PayslipLine(BASE_SALARY, base, baseInputs(month)));
        lines.addAll(section(items, LineCode.Section.EARNINGS));
        lines.add(new PayslipLine(CNSS_EMPLOYEE, cnss, rated(gross, rules.cnssEmployeeRate())));
        lines.add(new PayslipLine(IRPP, taxes.irpp(), taxes.irppInputs(inputs)));
        lines.add(new PayslipLine(CSS, taxes.css(), taxes.cssInputs()));
        lines.addAll(section(items, LineCode.Section.AFTER_TAX));
        lines.add(new PayslipLine(NET_PAY, net, Map.of()));
        lines.add(
                new PayslipLine(
                        CNSS_EMPLOYER, cnssEmployer, rated(gross, rules.cnssEmployerRate())));
        lines.add(new PayslipLine(EMPLOYER_COST, employerCost, Map.of()));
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

    private static Money sum(List<PayslipLine> items, Predicate<PayItem> which) {
        return items.stream()
                .filter(l -> which.test(PayItem.valueOf(l.code().name())))
                .map(PayslipLine::amount)
                .reduce(Money.ZERO, Money::plus);
    }

    private static List<PayslipLine> section(List<PayslipLine> items, LineCode.Section section) {
        return items.stream().filter(l -> l.code().section() == section).toList();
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

    static Money perMonth(BigDecimal annual) {
        return Money.of(annual.divide(MONTHS, MathContext.DECIMAL128));
    }

    private static Map<String, Object> rated(Money base, BigDecimal rate) {
        return Map.of("base", base.amount(), "rate", rate);
    }
}
