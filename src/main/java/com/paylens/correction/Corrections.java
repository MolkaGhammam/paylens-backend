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
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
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
    private final CorrectionData data;
    private final CorrectionRuns calculation;
    private final CorrectionDifferences differences;
    private final Today today;

    Corrections(
            PayrollRunRepository runs,
            EmployeeRepository employees,
            AppUserRepository users,
            RunHistory history,
            RuleVersions rules,
            JdbcTemplate jdbc,
            CorrectionData data,
            CorrectionRuns calculation,
            CorrectionDifferences differences,
            Today today) {
        this.runs = runs;
        this.employees = employees;
        this.users = users;
        this.history = history;
        this.rules = rules;
        this.jdbc = jdbc;
        this.data = data;
        this.calculation = calculation;
        this.differences = differences;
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
        return view(find(period, number));
    }

    @Transactional
    public CorrectionView calculate(String period, int number, String username) {
        PayrollRun run = find(period, number);
        calculation.calculate(run, username, today.now());
        runs.flush();
        return view(run);
    }

    @Transactional
    public CorrectionView approve(String period, int number, String username) {
        PayrollRun run = find(period, number);
        calculation.approve(run, username, today.now());
        runs.flush();
        return view(run);
    }

    private PayrollRun find(String period, int number) {
        return runs.findCorrection(regular(period).getPeriod(), number)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND"));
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
        data.baseline(run, e.getId())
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

    private CorrectionView view(PayrollRun run) {
        List<Person> people =
                data.employeesOf(run).stream()
                        .map(
                                e ->
                                        new Person(
                                                e.getNumber(),
                                                e.fullName(),
                                                data.changed(run, e.getId())))
                        .toList();
        PayPeriod p = PayPeriod.parse(run.getPeriod());
        return new CorrectionView(
                run.getPeriod(),
                run.getCorrectionNo(),
                run.getStatus(),
                run.getReason(),
                rules.validOn(p.firstDay()).orElseThrow().version(),
                people,
                differences.totals(run),
                differences.lines(run),
                approval(run),
                differences.periodNet(run),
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
