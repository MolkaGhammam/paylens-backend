package com.paylens.correction;

import com.paylens.payroll.run.RunStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;

/** What the correction screens read. Amounts are 3-decimal strings. */
public final class CorrectionViews {

    private CorrectionViews() {}

    record OpenCorrection(String reason, List<String> employeeIds) {}

    /** The reason is for payroll and HR only; employees never get this view. */
    record CorrectionView(
            String period,
            int number,
            RunStatus status,
            String reason,
            String ruleVersion,
            List<Person> employees,
            Totals totals,
            List<Line> lines,
            Approval approval,
            String periodNet,
            LocalDate paidOn) {}

    /** changed is true once HR moved at least one input of this person. */
    record Person(String number, String fullName, boolean changed) {}

    /** The difference against the previous versions; null until calculated. */
    record Totals(String net, String employerCost) {}

    record Line(String number, String fullName, List<Change> changes, String difference) {}

    /** from or to is null when the item was absent before or after. */
    public record Change(String itemCode, String from, String to) {}

    record Approval(String fullName, String fullNameAr, Instant at) {}
}
