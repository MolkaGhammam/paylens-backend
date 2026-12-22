package com.paylens.payslip;

import com.paylens.money.Money;
import com.paylens.payslip.Comparisons.Change;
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

    /**
     * netPay, paidOn, comparison and paid are null until the month is approved. paidOn is the day
     * the bank paid once paid is true, else the month's pay day. version is the latest approved one
     * (0 is the original) and correctedAt when a correction was approved.
     */
    record Row(
            String period,
            Status status,
            String netPay,
            LocalDate paidOn,
            Change comparison,
            Boolean paid,
            Integer version,
            Instant correctedAt) {}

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
            Integer daysPaid,
            Integer daysInPeriod,
            Change comparison,
            List<Line> lines,
            Boolean paid,
            Integer version,
            List<VersionInfo> versions,
            Correction correction,
            Integer previousVersion,
            List<PaymentInfo> payments) {

        static Detail notReady(String period) {
            return new Detail(
                    period,
                    Status.NOT_READY,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null,
                    null);
        }
    }

    /**
     * One version laid out as the printed document: everything stored, nothing recalculated.
     * versions run oldest first; replaces is the day the previous version was approved. Only the
     * last 4 digits of the RIB leave the server, and only paid payments are listed.
     */
    record Document(
            String period,
            int version,
            List<VersionInfo> versions,
            LocalDate replaces,
            CompanyInfo company,
            EmployeeInfo employee,
            int daysPaid,
            int daysInPeriod,
            List<Line> lines,
            String gross,
            String totalEarnings,
            String totalDeductions,
            String netPay,
            String employerCost,
            List<PaidPayment> payments,
            String ruleVersion,
            Instant calculatedAt) {}

    record CompanyInfo(String name, String address, String cnssNumber, String taxId) {}

    record EmployeeInfo(
            String number,
            String fullName,
            String jobTitle,
            String familySituation,
            int children,
            String ribEnd) {}

    record PaidPayment(LocalDate paidOn, String amount) {}

    /** Newest first; at is when the version was approved, or calculated if it was not yet. */
    record VersionInfo(int version, Instant at) {}

    /**
     * What a correction changed for this person, from codes only: the reason stays with payroll and
     * HR. difference is what was paid on top; paidOn is null until the bank paid it.
     */
    record Correction(
            int number,
            Instant at,
            List<com.paylens.correction.CorrectionViews.Change> changes,
            String difference,
            LocalDate paidOn) {}

    /**
     * One transfer of the month to this person: the original net, then each positive difference.
     */
    record PaymentInfo(LocalDate paidOn, String amount) {}

    /** was is the amount on the version this one replaced, only when it differs. */
    record Line(
            String code, String section, String amount, Map<String, Object> inputs, String was) {}

    /** Days paid and days in the month, read from the stored base salary inputs. */
    static int[] days(List<Line> lines) {
        Map<String, Object> base =
                lines.stream()
                        .filter(l -> l.code().equals("BASE_SALARY"))
                        .findFirst()
                        .orElseThrow()
                        .inputs();
        int paid =
                ((List<?>) base.get("segments"))
                        .stream()
                                .mapToInt(s -> ((Number) ((Map<?, ?>) s).get("days")).intValue())
                                .sum();
        return new int[] {paid, ((Number) base.get("daysInMonth")).intValue()};
    }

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
