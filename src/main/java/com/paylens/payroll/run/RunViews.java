package com.paylens.payroll.run;

import com.paylens.payroll.run.ReadinessCheck.Person;
import com.paylens.payslip.Comparisons.RunChange;
import java.time.Instant;
import java.util.List;

/** What the runs list and the run screen read. Amounts are 3-decimal strings. */
final class RunViews {

    private RunViews() {}

    record RunRow(
            String period, RunStatus status, Instant approvedAt, String totalNet, int toFix) {}

    record RunView(
            String period,
            RunStatus status,
            String ruleVersion,
            int readyCount,
            int total,
            List<Person> employees,
            int inputCount,
            Totals totals,
            RunChange comparison,
            Approval approval) {}

    /** Null until the run is approved. */
    record Approval(String fullName, String fullNameAr, Instant at) {}

    /** Null until the run is calculated. */
    record Totals(long headcount, String gross, String net, String employerCost) {}

    record OpenRun(String period) {}
}
