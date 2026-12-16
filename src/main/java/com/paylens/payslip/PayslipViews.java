package com.paylens.payslip;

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
            LocalDate paidOn,
            String ruleVersion,
            Instant calculatedAt,
            List<Line> lines) {

        static Detail notReady(String period) {
            return new Detail(period, Status.NOT_READY, null, null, null, null, null, null, null);
        }
    }

    record Line(String code, String section, String amount, Map<String, Object> inputs) {}
}
