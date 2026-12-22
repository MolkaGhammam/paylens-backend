package com.paylens.correction;

import com.paylens.api.ApiException;
import com.paylens.auth.AppUserRepository;
import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.inputs.InputViews.CorrectedInput;
import com.paylens.inputs.InputViews.CorrectionInputs;
import com.paylens.inputs.InputViews.CorrectionRow;
import com.paylens.inputs.InputViews.PeriodInputs;
import com.paylens.inputs.PayInputs;
import com.paylens.payroll.run.PayrollRun;
import com.paylens.payroll.run.PayrollRunRepository;
import com.paylens.payroll.run.RunHistory;
import com.paylens.payroll.run.RunStatus;
import com.paylens.payslip.PayslipRepository;
import com.paylens.period.PayPeriod;
import com.paylens.period.Today;
import java.math.BigDecimal;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.TreeSet;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** US-20: HR corrects the inputs of the employees in the open correction. */
@Service
public class CorrectionEdits {

    private final PayrollRunRepository runs;
    private final EmployeeRepository employees;
    private final AppUserRepository users;
    private final RunHistory history;
    private final PayInputs inputs;
    private final PayslipRepository payslips;
    private final CorrectionData data;
    private final JdbcTemplate jdbc;
    private final Today today;

    CorrectionEdits(
            PayrollRunRepository runs,
            EmployeeRepository employees,
            AppUserRepository users,
            RunHistory history,
            PayInputs inputs,
            PayslipRepository payslips,
            CorrectionData data,
            JdbcTemplate jdbc,
            Today today) {
        this.runs = runs;
        this.employees = employees;
        this.users = users;
        this.history = history;
        this.inputs = inputs;
        this.payslips = payslips;
        this.data = data;
        this.jdbc = jdbc;
        this.today = today;
    }

    /** The month's inputs with the open correction added, when there is one. */
    @Transactional(readOnly = true)
    public PeriodInputs withCorrection(PeriodInputs month) {
        return runs.findCorrections(month.period()).stream()
                .filter(c -> !c.isApproved())
                .findFirst()
                .map(
                        c ->
                                new PeriodInputs(
                                        month.period(), month.locked(), month.employees(), view(c)))
                .orElse(month);
    }

    @Transactional
    public PeriodInputs put(
            String period, int no, String number, String item, String value, String by) {
        PayrollRun run = editable(period, no);
        Employee e = member(run, number);
        BigDecimal amount = inputs.parse(item, value, PayPeriod.parse(period));
        Map<String, BigDecimal> before = data.current(run, e.getId());
        Instant at = today.now();
        Long userId = users.findByUsername(by).orElseThrow().getId();
        jdbc.update(
                """
                INSERT INTO correction_input (run_id, employee_id, item_code, value, entered_by, entered_at)
                VALUES (?, ?, ?, ?, ?, ?)
                ON CONFLICT (run_id, employee_id, item_code)
                DO UPDATE SET value = EXCLUDED.value, entered_by = EXCLUDED.entered_by,
                              entered_at = EXCLUDED.entered_at
                """,
                run.getId(),
                e.getId(),
                item,
                amount,
                userId,
                Timestamp.from(at));
        return changed(run, e, item, before.get(item), amount, by, at);
    }

    @Transactional
    public PeriodInputs remove(String period, int no, String number, String item, String by) {
        PayrollRun run = editable(period, no);
        Employee e = member(run, number);
        inputs.unitOf(item);
        Map<String, BigDecimal> before = data.current(run, e.getId());
        jdbc.update(
                "DELETE FROM correction_input WHERE run_id = ? AND employee_id = ? AND item_code = ?",
                run.getId(),
                e.getId(),
                item);
        return changed(run, e, item, before.get(item), null, by, today.now());
    }

    private PeriodInputs changed(
            PayrollRun run,
            Employee e,
            String item,
            BigDecimal from,
            BigDecimal to,
            String by,
            Instant at) {
        boolean same = from == null ? to == null : to != null && from.compareTo(to) == 0;
        if (!same) {
            String unit = inputs.unitOf(item);
            history.correctionInputChanged(
                    run,
                    by,
                    at,
                    e.fullName(),
                    item,
                    from == null ? null : PayInputs.text(unit, from),
                    to == null ? null : PayInputs.text(unit, to));
            if (run.getStatus() == RunStatus.CALCULATED) {
                payslips.deleteByRunId(run.getId());
                run.backToDraft();
            }
        }
        return withCorrection(inputs.of(run.getPeriod()));
    }

    private PayrollRun editable(String period, int no) {
        String parsed;
        try {
            parsed = PayPeriod.parse(period).toString();
        } catch (IllegalArgumentException ex) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "PERIOD_INVALID");
        }
        PayrollRun run =
                runs.findCorrection(parsed, no)
                        .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "RUN_NOT_FOUND"));
        if (run.isApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_LOCKED");
        }
        return run;
    }

    private Employee member(PayrollRun run, String number) {
        Employee e =
                employees
                        .findByNumber(number)
                        .orElseThrow(
                                () -> new ApiException(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND"));
        if (data.employeesOf(run).stream().noneMatch(m -> m.getId().equals(e.getId()))) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "EMPLOYEE_NOT_IN_CORRECTION");
        }
        return e;
    }

    private CorrectionInputs view(PayrollRun run) {
        List<CorrectionRow> rows = data.employeesOf(run).stream().map(e -> row(run, e)).toList();
        return new CorrectionInputs(run.getCorrectionNo(), run.getStatus(), run.getReason(), rows);
    }

    private CorrectionRow row(PayrollRun run, Employee e) {
        Map<String, BigDecimal> was = data.baseline(run, e.getId());
        Map<String, BigDecimal> now = data.current(run, e.getId());
        TreeSet<String> items = new TreeSet<>(was.keySet());
        items.addAll(now.keySet());
        List<CorrectedInput> list =
                inputs.items().stream()
                        .filter(i -> items.contains(i.code()))
                        .map(
                                i ->
                                        new CorrectedInput(
                                                i.code(),
                                                text(i.unit(), now.get(i.code())),
                                                text(i.unit(), was.get(i.code()))))
                        .toList();
        return new CorrectionRow(e.getNumber(), e.fullName(), list);
    }

    private static String text(String unit, BigDecimal value) {
        return value == null ? null : PayInputs.text(unit, value);
    }
}
