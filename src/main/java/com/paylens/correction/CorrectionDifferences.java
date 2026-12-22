package com.paylens.correction;

import com.paylens.correction.CorrectionViews.Change;
import com.paylens.correction.CorrectionViews.Line;
import com.paylens.correction.CorrectionViews.Totals;
import com.paylens.inputs.PayInputs;
import com.paylens.money.Money;
import com.paylens.payroll.run.PayrollRun;
import com.paylens.payroll.run.RunStatus;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** What a calculated correction changes, read from the stored payslips and never recalculated. */
@Component
class CorrectionDifferences {

    private record Difference(
            long employeeId, String number, String fullName, BigDecimal net, BigDecimal cost) {}

    private final JdbcTemplate jdbc;
    private final CorrectionData data;
    private final PayInputs inputs;

    CorrectionDifferences(JdbcTemplate jdbc, CorrectionData data, PayInputs inputs) {
        this.jdbc = jdbc;
        this.data = data;
        this.inputs = inputs;
    }

    /** Null until the correction is calculated. */
    Totals totals(PayrollRun run) {
        if (run.getStatus() == RunStatus.DRAFT) {
            return null;
        }
        List<Difference> all = differences(run);
        return new Totals(
                text(all.stream().map(Difference::net).reduce(BigDecimal.ZERO, BigDecimal::add)),
                text(all.stream().map(Difference::cost).reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    List<Line> lines(PayrollRun run) {
        if (run.getStatus() == RunStatus.DRAFT) {
            return List.of();
        }
        return differences(run).stream()
                .map(d -> new Line(d.number, d.fullName, changes(run, d.employeeId), text(d.net)))
                .toList();
    }

    /** The month's net pay over the latest version of every payslip; once approved. */
    String periodNet(PayrollRun run) {
        if (!run.isApproved()) {
            return null;
        }
        return text(
                jdbc.queryForObject(
                        """
                        SELECT coalesce(sum(net), 0) FROM (
                            SELECT DISTINCT ON (p.employee_id) p.net
                            FROM payslip p JOIN payroll_run r ON r.id = p.run_id
                            WHERE r.period = ? AND r.status IN ('APPROVED', 'PAID')
                              AND (r.kind = 'REGULAR' OR r.correction_no <= ?)
                            ORDER BY p.employee_id, p.version DESC
                        ) latest
                        """,
                        BigDecimal.class,
                        run.getPeriod(),
                        run.getCorrectionNo()));
    }

    /** The items that differ from what the correction started from, in catalogue order. */
    List<String> items(PayrollRun run) {
        List<String> changed = new ArrayList<>();
        data.employeesOf(run)
                .forEach(
                        e ->
                                changes(run, e.getId())
                                        .forEach(
                                                c -> {
                                                    if (!changed.contains(c.itemCode())) {
                                                        changed.add(c.itemCode());
                                                    }
                                                }));
        return inputs.items().stream().map(i -> i.code()).filter(changed::contains).toList();
    }

    private List<Change> changes(PayrollRun run, Long employeeId) {
        Map<String, BigDecimal> was = data.baseline(run, employeeId);
        Map<String, BigDecimal> now = data.current(run, employeeId);
        return inputs.items().stream()
                .filter(
                        i -> {
                            BigDecimal a = was.get(i.code());
                            BigDecimal b = now.get(i.code());
                            return a == null ? b != null : b == null || a.compareTo(b) != 0;
                        })
                .map(
                        i ->
                                new Change(
                                        i.code(),
                                        was.containsKey(i.code())
                                                ? PayInputs.text(i.unit(), was.get(i.code()))
                                                : null,
                                        now.containsKey(i.code())
                                                ? PayInputs.text(i.unit(), now.get(i.code()))
                                                : null))
                .toList();
    }

    private List<Difference> differences(PayrollRun run) {
        return jdbc.query(
                """
                SELECT e.id, e.number, trim(e.first_name || ' ' || e.last_name) AS full_name,
                       p.net - o.net AS net, p.employer_cost - o.employer_cost AS cost
                FROM payslip p
                JOIN payslip o ON o.id = p.replaces_payslip_id
                JOIN employee e ON e.id = p.employee_id
                WHERE p.run_id = ?
                ORDER BY e.number
                """,
                (rs, i) ->
                        new Difference(
                                rs.getLong("id"),
                                rs.getString("number"),
                                rs.getString("full_name"),
                                rs.getBigDecimal("net"),
                                rs.getBigDecimal("cost")),
                run.getId());
    }

    private static String text(BigDecimal amount) {
        return Money.of(amount).toString();
    }
}
