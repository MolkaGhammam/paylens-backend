package com.paylens.correction;

import com.paylens.payroll.run.PayrollRunRepository;
import com.paylens.payroll.run.RunStatus;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import org.springframework.stereotype.Component;

/** A month's corrections in short, for the runs list and the run screen. */
@Component
public class CorrectionSummaries {

    /** items are the pay items HR changed; difference is null until calculated. */
    public record Summary(
            int number,
            RunStatus status,
            List<String> items,
            String difference,
            LocalDate paidOn,
            Instant approvedAt) {}

    private final PayrollRunRepository runs;
    private final CorrectionDifferences differences;

    CorrectionSummaries(PayrollRunRepository runs, CorrectionDifferences differences) {
        this.runs = runs;
        this.differences = differences;
    }

    /** What HR changed for one person in a correction, against what it started from. */
    public List<CorrectionViews.Change> changes(long runId, long employeeId) {
        return runs.findById(runId)
                .map(run -> differences.changes(run, employeeId))
                .orElse(List.of());
    }

    public List<Summary> of(String period) {
        return runs.findCorrections(period).stream()
                .map(
                        c -> {
                            var totals = differences.totals(c);
                            return new Summary(
                                    c.getCorrectionNo(),
                                    c.getStatus(),
                                    differences.items(c),
                                    totals == null ? null : totals.net(),
                                    c.getPaidOn(),
                                    c.getApprovedAt());
                        })
                .toList();
    }
}
