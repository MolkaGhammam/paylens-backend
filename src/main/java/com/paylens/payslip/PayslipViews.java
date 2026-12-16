package com.paylens.payslip;

import com.paylens.money.Money;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

/** What the payslip screens read. Amounts are 3-decimal strings, inputs exact decimal strings. */
final class PayslipViews {

    private PayslipViews() {}

    enum Status {
        APPROVED,
        NOT_READY
    }

    /** netPay and paidOn are null until the month is approved. */
    record Row(String period, Status status, String netPay, LocalDate paidOn) {}

    /**
     * An employee gets only period and status while the month is not approved; HR and payroll also
     * get the amounts of a calculated month.
     */
    record Detail(
            String period,
            Status status,
            String netPay,
            String gross,
            String employerCost,
            String taxes,
            LocalDate paidOn,
            String ruleVersion,
            LocalDate ruleValidFrom,
            Instant calculatedAt,
            List<Line> lines) {

        static Detail notReady(String period) {
            return new Detail(
                    period, Status.NOT_READY, null, null, null, null, null, null, null, null, null);
        }
    }

    record Line(String code, String section, String amount, Map<String, Object> inputs) {}

    /**
     * The taxes withheld: income tax plus the solidarity contribution, as the payslip groups them.
     */
    static String taxes(List<Line> lines) {
        return lines.stream()
                .filter(l -> l.code().equals("IRPP") || l.code().equals("CSS"))
                .map(l -> Money.of(l.amount()))
                .reduce(Money.ZERO, Money::plus)
                .toString();
    }
}
