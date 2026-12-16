package com.paylens.payroll.engine;

import com.paylens.money.Money;
import java.math.BigDecimal;
import java.math.MathContext;
import java.util.Map;

/** The payslip line of one monthly input, with the values "Why?" shows next to its formula. */
final class ItemLines {

    private ItemLines() {}

    static PayslipLine of(PayInput input, EmployeeMonth month, RuleVersion rules) {
        BigDecimal value = input.value();
        BigDecimal salary = month.firstSalary().amount();
        return switch (input.item()) {
            case OVERTIME -> overtime(value, salary, rules);
            case UNPAID_ABSENCE -> absence(value, salary, rules);
            case SALARY_ADVANCE -> amount(input.item(), Money.of(value).negate(), value);
            case BONUS, EXPENSE_REIMBURSEMENT -> amount(input.item(), Money.of(value), value);
        };
    }

    private static PayslipLine overtime(BigDecimal hours, BigDecimal salary, RuleVersion rules) {
        BigDecimal factor = BigDecimal.ONE.add(rules.overtimePremium());
        BigDecimal pay = hours.multiply(salary).multiply(factor);
        return new PayslipLine(
                LineCode.OVERTIME,
                Money.of(pay.divide(rules.hoursPerMonth(), MathContext.DECIMAL128)),
                Map.of(
                        "hours", hours,
                        "salary", salary,
                        "hoursPerMonth", rules.hoursPerMonth(),
                        "factor", factor));
    }

    private static PayslipLine absence(BigDecimal days, BigDecimal salary, RuleVersion rules) {
        BigDecimal lost =
                days.multiply(salary).divide(rules.daysPerMonth(), MathContext.DECIMAL128);
        return new PayslipLine(
                LineCode.UNPAID_ABSENCE,
                Money.of(lost).negate(),
                Map.of("days", days, "salary", salary, "daysPerMonth", rules.daysPerMonth()));
    }

    private static PayslipLine amount(PayItem item, Money amount, BigDecimal value) {
        return new PayslipLine(item.line(), amount, Map.of("amount", value));
    }
}
