package com.paylens.correction;

import com.paylens.api.ApiException;
import com.paylens.auth.AppUser;
import com.paylens.auth.AppUserRepository;
import com.paylens.correction.CorrectionViews.Approval;
import com.paylens.correction.CorrectionViews.CorrectionView;
import com.paylens.correction.CorrectionViews.Person;
import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.payroll.run.PayrollRun;
import com.paylens.payroll.run.PayrollRunRepository;
import com.paylens.payroll.run.RunHistory;
import com.paylens.period.PayPeriod;
import com.paylens.period.Today;
import com.paylens.rules.RuleVersions;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * US-19: a correction re-pays some employees of an approved month. Opening one copies their inputs;
 * the approved run, payslips and inputs are never touched.
 */
@Service
public class Corrections {

    private final PayrollRunRepository runs;
    private final EmployeeRepository employees;
    private final AppUserRepository users;
    private final RunHistory history;
    private final RuleVersions rules;
    private final JdbcTemplate jdbc;
    private final Today today;

    Corrections(
            PayrollRunRepository runs,
            EmployeeRepository employees,
            AppUserRepository users,
            RunHistory history,
            RuleVersions rules,
            JdbcTemplate jdbc,
            Today today) {
        this.runs = runs;
        this.employees = employees;
        this.users = users;
        this.history = history;
        this.rules = rules;
        this.jdbc = jdbc;
        this.today = today;
    }

    @Transactional
    public CorrectionView open(
            String period, String reason, List<String> numbers, String username) {
        return open(period, reason, numbers, username, today.now());
    }

    @Transactional
    CorrectionView open(
            String period, String reason, List<String> numbers, String username, Instant at) {
        String text = reason == null ? "" : reason.trim();
        if (text.length() < 3 || text.length() > 200) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRECTION_REASON_REQUIRED");
        }
        PayrollRun regular = regular(period);
        if (!regular.isApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_APPROVED");
        }
        List<PayrollRun> existing = runs.findCorrections(regular.getPeriod());
        if (existing.stream().anyMatch(c -> !c.isApproved())) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_ALREADY_OPEN");
        }
        List<Employee> chosen = chosen(regular, numbers);
        Long userId = users.findByUsername(username).orElseThrow().getId();
        PayrollRun run =
                runs.saveAndFlush(
                        PayrollRun.correction(regular, existing.size() + 1, text, userId, at));
        for (Employee e : chosen) {
            jdbc.update(
                    "INSERT INTO correction_employee (run_id, employee_id) VALUES (?, ?)",
                    run.getId(),
                    e.getId());
            copyInputs(run, e, userId, at);
        }
        history.correctionOpened(run, username, at, chosen.size());
        return view(run);
    }

    @Transactional(readOnly = true)
    public CorrectionView get(String period, int number) {
        return view(
                runs.findCorrection(regular(period).getPeriod(), number)
                        .orElseThrow(
                                () -> new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND")));
    }

    private List<Employee> chosen(PayrollRun regular, List<String> numbers) {
        List<String> distinct = numbers == null ? List.of() : numbers.stream().distinct().toList();
        if (distinct.isEmpty()) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "CORRECTION_EMPLOYEES_REQUIRED");
        }
        List<Employee> chosen = new ArrayList<>();
        for (String number : distinct) {
            Employee e =
                    employees
                            .findByNumber(number)
                            .orElseThrow(
                                    () ->
                                            new ApiException(
                                                    HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND"));
            Integer payslips =
                    jdbc.queryForObject(
                            "SELECT count(*) FROM payslip WHERE run_id = ? AND employee_id = ?",
                            Integer.class,
                            regular.getId(),
                            e.getId());
            if (payslips == 0) {
                throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "EMPLOYEE_NOT_IN_RUN");
            }
            chosen.add(e);
        }
        chosen.sort((a, b) -> a.getNumber().compareTo(b.getNumber()));
        return chosen;
    }

    private void copyInputs(PayrollRun run, Employee e, Long userId, Instant at) {
        baseline(run, e.getId())
                .forEach(
                        (item, value) ->
                                jdbc.update(
                                        """
                                        INSERT INTO correction_input
                                            (run_id, employee_id, item_code, value, entered_by, entered_at)
                                        VALUES (?, ?, ?, ?, ?, ?)
                                        """,
                                        run.getId(),
                                        e.getId(),
                                        item,
                                        value,
                                        userId,
                                        Timestamp.from(at)));
    }

    /**
     * The inputs of the latest approved version before this correction: an earlier approved
     * correction that had this employee, else the month's own inputs.
     */
    private Map<String, BigDecimal> baseline(PayrollRun run, Long employeeId) {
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

    private Map<String, BigDecimal> current(PayrollRun run, Long employeeId) {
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

    private static boolean same(Map<String, BigDecimal> a, Map<String, BigDecimal> b) {
        return a.keySet().equals(b.keySet())
                && a.entrySet().stream()
                        .allMatch(en -> en.getValue().compareTo(b.get(en.getKey())) == 0);
    }

    private CorrectionView view(PayrollRun run) {
        List<Person> people =
                jdbc
                        .queryForList(
                                "SELECT employee_id FROM correction_employee WHERE run_id = ?",
                                Long.class,
                                run.getId())
                        .stream()
                        .map(id -> employees.findById(id).orElseThrow())
                        .sorted((a, b) -> a.getNumber().compareTo(b.getNumber()))
                        .map(
                                e ->
                                        new Person(
                                                e.getNumber(),
                                                e.fullName(),
                                                !same(
                                                        baseline(run, e.getId()),
                                                        current(run, e.getId()))))
                        .toList();
        PayPeriod p = PayPeriod.parse(run.getPeriod());
        return new CorrectionView(
                run.getPeriod(),
                run.getCorrectionNo(),
                run.getStatus(),
                run.getReason(),
                rules.validOn(p.firstDay()).orElseThrow().version(),
                people,
                null,
                List.of(),
                approval(run),
                null,
                run.getPaidOn());
    }

    private Approval approval(PayrollRun run) {
        if (run.getApprovedBy() == null) {
            return null;
        }
        AppUser by = users.findById(run.getApprovedBy()).orElseThrow();
        return new Approval(by.getFullName(), by.getFullNameAr(), run.getApprovedAt());
    }

    private PayrollRun regular(String period) {
        String parsed;
        try {
            parsed = PayPeriod.parse(period).toString();
        } catch (IllegalArgumentException e) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PERIOD_INVALID");
        }
        return runs.findRegular(parsed)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND"));
    }
}
