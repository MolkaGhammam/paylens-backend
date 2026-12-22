package com.paylens.payslip;

import com.paylens.money.Money;
import com.paylens.period.PayPeriod;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Compares a month with the month before, from stored payslips only (US-09), each month at its
 * latest approved version. A month with no calculated month before it has nothing to compare with.
 */
@Component
public class Comparisons {

    public enum Code {
        SAME_AS_PREVIOUS,
        SALARY_CHANGE,
        NET_CHANGE
    }

    /** salaryFrom, salaryTo and since are set only for a salary change. */
    public record Change(
            Code code,
            String previousPeriod,
            String difference,
            String salaryFrom,
            String salaryTo,
            LocalDate since) {}

    /** from is null for someone who joined, to for someone who left. */
    public record EmployeeChange(String employeeName, String from, String to) {}

    public enum Reason {
        JOINED,
        LEFT,
        INPUT,
        SALARY_CHANGED,
        RULE_VERSION_CHANGED,
        OTHER
    }

    public record Input(String itemCode, String value) {}

    /** One person whose net moved; on is the join or leave date, from and to the monthly salary. */
    public record Line(
            String employeeName,
            Reason reason,
            String difference,
            LocalDate on,
            List<Input> inputs,
            String from,
            String to) {}

    /** A rule parameter whose value differs between the two months' rule versions. */
    public record RuleChange(String code, String from, String to, String version) {}

    /** lines are sorted by the size of the change, biggest first, and add up to difference. */
    public record RunChange(
            String previousPeriod,
            String difference,
            List<EmployeeChange> changes,
            List<Line> lines,
            List<RuleChange> ruleChanges) {}

    private record Stored(
            String name,
            BigDecimal salary,
            BigDecimal net,
            LocalDate hired,
            LocalDate leaves,
            long ruleVersionId) {}

    private final JdbcTemplate jdbc;

    Comparisons(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    public Optional<Change> ofEmployee(long employeeId, PayPeriod period) {
        Map<Long, Stored> now = payslips(period, employeeId);
        Map<Long, Stored> before = payslips(period.previous(), employeeId);
        if (now.isEmpty() || before.isEmpty()) {
            return Optional.empty();
        }
        Stored current = now.get(employeeId);
        Stored previous = before.get(employeeId);
        Money difference = Money.of(current.net()).minus(Money.of(previous.net()));
        String previousPeriod = period.previous().toString();
        if (difference.isZero()) {
            return Optional.of(
                    new Change(Code.SAME_AS_PREVIOUS, previousPeriod, "0.000", null, null, null));
        }
        if (current.salary().compareTo(previous.salary()) != 0) {
            return Optional.of(
                    new Change(
                            Code.SALARY_CHANGE,
                            previousPeriod,
                            difference.toString(),
                            Money.of(previous.salary()).toString(),
                            Money.of(current.salary()).toString(),
                            salarySince(employeeId, period)));
        }
        return Optional.of(
                new Change(
                        Code.NET_CHANGE, previousPeriod, difference.toString(), null, null, null));
    }

    /**
     * Joiners, leavers and salary changes explain most of a difference; family changes do not show.
     */
    public Optional<RunChange> ofRun(PayPeriod period) {
        Map<Long, Stored> now = payslips(period, null);
        Map<Long, Stored> before = payslips(period.previous(), null);
        if (now.isEmpty() || before.isEmpty()) {
            return Optional.empty();
        }
        long versionNow = now.values().iterator().next().ruleVersionId();
        long versionBefore = before.values().iterator().next().ruleVersionId();
        List<RuleChange> rules = ruleChanges(versionBefore, versionNow);
        Map<Long, List<Input>> inputs = inputs(period);
        Set<Long> everyone = new TreeSet<>(now.keySet());
        everyone.addAll(before.keySet());
        List<EmployeeChange> changes = new ArrayList<>();
        List<Line> lines = new ArrayList<>();
        for (Long id : everyone) {
            Stored a = before.get(id);
            Stored b = now.get(id);
            if (a == null || b == null || a.salary().compareTo(b.salary()) != 0) {
                changes.add(new EmployeeChange((b == null ? a : b).name(), salary(a), salary(b)));
            }
            Money difference = net(b).minus(net(a));
            if (!difference.isZero()) {
                List<Input> theirs = inputs.getOrDefault(id, List.of());
                lines.add(line(a, b, difference, theirs, period, !rules.isEmpty()));
            }
        }
        lines.sort(
                Comparator.comparing((Line l) -> Money.of(l.difference()).amount().abs())
                        .reversed());
        return Optional.of(
                new RunChange(
                        period.previous().toString(),
                        total(now).minus(total(before)).toString(),
                        changes,
                        lines,
                        rules));
    }

    private static Line line(
            Stored a,
            Stored b,
            Money difference,
            List<Input> inputs,
            PayPeriod period,
            boolean rulesChanged) {
        String name = (b == null ? a : b).name();
        String change = difference.toString();
        if (a == null) {
            return new Line(name, Reason.JOINED, change, b.hired(), inputs, null, null);
        }
        if (b == null || (b.leaves() != null && !b.leaves().isAfter(period.lastDay()))) {
            return new Line(name, Reason.LEFT, change, a.leaves(), inputs, null, null);
        }
        if (!inputs.isEmpty()) {
            return new Line(name, Reason.INPUT, change, null, inputs, null, null);
        }
        if (a.salary().compareTo(b.salary()) != 0) {
            return new Line(
                    name, Reason.SALARY_CHANGED, change, null, inputs, salary(a), salary(b));
        }
        Reason reason = rulesChanged ? Reason.RULE_VERSION_CHANGED : Reason.OTHER;
        return new Line(name, reason, change, null, inputs, null, null);
    }

    private List<RuleChange> ruleChanges(long before, long now) {
        if (before == now) {
            return List.of();
        }
        return jdbc.query(
                """
                SELECT a.code, a.value AS before, b.value AS now, v.version
                FROM rule_parameter a
                JOIN rule_parameter b ON b.code = a.code AND b.rule_version_id = ?
                JOIN rule_version v ON v.id = b.rule_version_id
                WHERE a.rule_version_id = ? AND a.value <> b.value
                ORDER BY a.code
                """,
                (rs, i) ->
                        new RuleChange(
                                rs.getString("code"),
                                fraction(rs.getBigDecimal("before")),
                                fraction(rs.getBigDecimal("now")),
                                rs.getString("version")),
                now,
                before);
    }

    private Map<Long, List<Input>> inputs(PayPeriod period) {
        Map<Long, List<Input>> found = new HashMap<>();
        jdbc.query(
                """
                SELECT i.employee_id, i.item_code, i.value, t.unit
                FROM pay_input i JOIN pay_item t ON t.code = i.item_code
                WHERE i.period = ? ORDER BY i.item_code
                """,
                rs -> {
                    BigDecimal value = rs.getBigDecimal("value");
                    found.computeIfAbsent(rs.getLong("employee_id"), k -> new ArrayList<>())
                            .add(
                                    new Input(
                                            rs.getString("item_code"),
                                            "AMOUNT".equals(rs.getString("unit"))
                                                    ? Money.of(value).toString()
                                                    : value.setScale(2, RoundingMode.UNNECESSARY)
                                                            .toPlainString()));
                },
                period.toString());
        return found;
    }

    private static String fraction(BigDecimal value) {
        BigDecimal plain = value.stripTrailingZeros();
        return (plain.scale() < 0 ? plain.setScale(0) : plain).toPlainString();
    }

    private static Money net(Stored s) {
        return s == null ? Money.ZERO : Money.of(s.net());
    }

    private Map<Long, Stored> payslips(PayPeriod period, Long employeeId) {
        Map<Long, Stored> found = new HashMap<>();
        jdbc.query(
                """
                SELECT DISTINCT ON (p.employee_id)
                       p.employee_id, e.first_name || ' ' || e.last_name AS name, p.net,
                       e.hire_date, e.end_date, p.rule_version_id,
                       (SELECT s.monthly_gross FROM salary s
                        WHERE s.employee_id = p.employee_id AND s.valid_from <= ?
                        ORDER BY s.valid_from DESC LIMIT 1) AS salary
                FROM payslip p
                JOIN payroll_run r ON r.id = p.run_id
                JOIN employee e ON e.id = p.employee_id
                WHERE r.period = ? AND (r.kind = 'REGULAR' OR r.status IN ('APPROVED', 'PAID'))
                  AND (CAST(? AS BIGINT) IS NULL OR p.employee_id = ?)
                ORDER BY p.employee_id, p.version DESC
                """,
                rs -> {
                    found.put(
                            rs.getLong("employee_id"),
                            new Stored(
                                    rs.getString("name"),
                                    rs.getBigDecimal("salary"),
                                    rs.getBigDecimal("net"),
                                    rs.getObject("hire_date", LocalDate.class),
                                    rs.getObject("end_date", LocalDate.class),
                                    rs.getLong("rule_version_id")));
                },
                period.lastDay(),
                period.toString(),
                employeeId,
                employeeId);
        return found;
    }

    private LocalDate salarySince(long employeeId, PayPeriod period) {
        return jdbc.queryForObject(
                """
                SELECT max(valid_from) FROM salary
                WHERE employee_id = ? AND valid_from <= ?
                """,
                LocalDate.class,
                employeeId,
                period.lastDay());
    }

    private static Money total(Map<Long, Stored> payslips) {
        return payslips.values().stream()
                .map(s -> Money.of(s.net()))
                .reduce(Money.ZERO, Money::plus);
    }

    private static String salary(Stored s) {
        return s == null ? null : Money.of(s.salary()).toString();
    }
}
