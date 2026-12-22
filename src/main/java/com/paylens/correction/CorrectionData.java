package com.paylens.correction;

import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.payroll.run.PayrollRun;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Reads the inputs a correction started from and the ones it holds now. */
@Component
class CorrectionData {

    private final JdbcTemplate jdbc;
    private final EmployeeRepository employees;

    CorrectionData(JdbcTemplate jdbc, EmployeeRepository employees) {
        this.jdbc = jdbc;
        this.employees = employees;
    }

    /** The employees of a correction, by number. */
    List<Employee> employeesOf(PayrollRun run) {
        return jdbc
                .queryForList(
                        "SELECT employee_id FROM correction_employee WHERE run_id = ?",
                        Long.class,
                        run.getId())
                .stream()
                .map(id -> employees.findById(id).orElseThrow())
                .sorted((a, b) -> a.getNumber().compareTo(b.getNumber()))
                .toList();
    }

    boolean changed(PayrollRun run, Long employeeId) {
        return !same(baseline(run, employeeId), current(run, employeeId));
    }

    /**
     * The inputs of the latest approved version before this correction: an earlier approved
     * correction that had this employee, else the month's own inputs.
     */
    Map<String, BigDecimal> baseline(PayrollRun run, Long employeeId) {
        List<Long> source =
                jdbc.queryForList(
                        """
                        SELECT c.id FROM payroll_run c
                        JOIN correction_employee ce ON ce.run_id = c.id
                        WHERE c.period = ? AND c.kind = 'CORRECTION'
                          AND c.status IN ('APPROVED', 'PAID') AND c.correction_no < ?
                          AND ce.employee_id = ?
                        ORDER BY c.correction_no DESC LIMIT 1
                        """,
                        Long.class,
                        run.getPeriod(),
                        run.getCorrectionNo(),
                        employeeId);
        Map<String, BigDecimal> values = new HashMap<>();
        jdbc.query(
                source.isEmpty()
                        ? "SELECT item_code, value FROM pay_input WHERE period = ? AND employee_id = ?"
                        : "SELECT item_code, value FROM correction_input WHERE run_id = ? AND employee_id = ?",
                rs -> {
                    values.put(rs.getString(1), rs.getBigDecimal(2));
                },
                source.isEmpty() ? run.getPeriod() : source.get(0),
                employeeId);
        return values;
    }

    Map<String, BigDecimal> current(PayrollRun run, Long employeeId) {
        Map<String, BigDecimal> values = new HashMap<>();
        jdbc.query(
                "SELECT item_code, value FROM correction_input WHERE run_id = ? AND employee_id = ?",
                rs -> {
                    values.put(rs.getString(1), rs.getBigDecimal(2));
                },
                run.getId(),
                employeeId);
        return values;
    }

    static boolean same(Map<String, BigDecimal> a, Map<String, BigDecimal> b) {
        return a.keySet().equals(b.keySet())
                && a.entrySet().stream()
                        .allMatch(en -> en.getValue().compareTo(b.get(en.getKey())) == 0);
    }
}
