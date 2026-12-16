package com.paylens.payslip;

import com.paylens.money.Money;
import com.paylens.period.PayPeriod;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.TreeSet;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * Compares a month with the month before, from stored payslips only (US-09). A month with no
 * calculated month before it has nothing to compare with.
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

    public record RunChange(
            String previousPeriod, String difference, List<EmployeeChange> changes) {}

    private record Stored(String name, BigDecimal gross, BigDecimal net) {}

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
        if (current.gross().compareTo(previous.gross()) != 0) {
            return Optional.of(
                    new Change(
                            Code.SALARY_CHANGE,
                            previousPeriod,
                            difference.toString(),
                            Money.of(previous.gross()).toString(),
                            Money.of(current.gross()).toString(),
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
        Set<Long> everyone = new TreeSet<>(now.keySet());
        everyone.addAll(before.keySet());
        List<EmployeeChange> changes = new ArrayList<>();
        for (Long id : everyone) {
            Stored a = before.get(id);
            Stored b = now.get(id);
            if (a == null || b == null || a.gross().compareTo(b.gross()) != 0) {
                changes.add(new EmployeeChange((b == null ? a : b).name(), gross(a), gross(b)));
            }
        }
        return Optional.of(
                new RunChange(
                        period.previous().toString(),
                        total(now).minus(total(before)).toString(),
                        changes));
    }

    private Map<Long, Stored> payslips(PayPeriod period, Long employeeId) {
        Map<Long, Stored> found = new HashMap<>();
        jdbc.query(
                """
                SELECT p.employee_id, e.first_name || ' ' || e.last_name AS name, p.gross, p.net
                FROM payslip p
                JOIN payroll_run r ON r.id = p.run_id
                JOIN employee e ON e.id = p.employee_id
                WHERE r.period = ? AND (CAST(? AS BIGINT) IS NULL OR p.employee_id = ?)
                """,
                rs -> {
                    found.put(
                            rs.getLong("employee_id"),
                            new Stored(
                                    rs.getString("name"),
                                    rs.getBigDecimal("gross"),
                                    rs.getBigDecimal("net")));
                },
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
                period.firstDay());
    }

    private static Money total(Map<Long, Stored> payslips) {
        return payslips.values().stream()
                .map(s -> Money.of(s.net()))
                .reduce(Money.ZERO, Money::plus);
    }

    private static String gross(Stored s) {
        return s == null ? null : Money.of(s.gross()).toString();
    }
}
