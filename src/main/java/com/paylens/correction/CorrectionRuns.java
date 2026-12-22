package com.paylens.correction;

import com.paylens.api.ApiException;
import com.paylens.auth.AppUserRepository;
import com.paylens.employee.Employee;
import com.paylens.employee.FamilySituation;
import com.paylens.employee.Salary;
import com.paylens.employee.SalaryRepository;
import com.paylens.payroll.engine.EmployeeMonth;
import com.paylens.payroll.engine.PayInput;
import com.paylens.payroll.engine.PayItem;
import com.paylens.payroll.engine.PayrollEngine;
import com.paylens.payroll.engine.RuleVersion;
import com.paylens.payroll.run.PayrollRun;
import com.paylens.payroll.run.ReadinessCheck;
import com.paylens.payroll.run.RunCalculation;
import com.paylens.payroll.run.RunHistory;
import com.paylens.payroll.run.RunStatus;
import com.paylens.payslip.Payslip;
import com.paylens.payslip.PayslipRepository;
import com.paylens.period.PayPeriod;
import com.paylens.rules.RuleVersions;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/**
 * US-21: recalculates the employees of a correction with the month's rules, the family situation
 * their payslip was calculated with and the corrected inputs, and stores each result as the next
 * version of their payslip.
 */
@Component
class CorrectionRuns {

    /** The latest approved version of an employee's payslip for the month: the "before". */
    private record Before(
            long id,
            BigDecimal net,
            BigDecimal employerCost,
            String maritalStatus,
            Integer children) {}

    private final CorrectionData data;
    private final SalaryRepository salaries;
    private final PayslipRepository payslips;
    private final RunCalculation calculation;
    private final RunHistory history;
    private final RuleVersions rules;
    private final AppUserRepository users;
    private final JdbcTemplate jdbc;

    CorrectionRuns(
            CorrectionData data,
            SalaryRepository salaries,
            PayslipRepository payslips,
            RunCalculation calculation,
            RunHistory history,
            RuleVersions rules,
            AppUserRepository users,
            JdbcTemplate jdbc) {
        this.data = data;
        this.salaries = salaries;
        this.payslips = payslips;
        this.calculation = calculation;
        this.history = history;
        this.rules = rules;
        this.users = users;
        this.jdbc = jdbc;
    }

    /**
     * Calculates everyone first and saves only if the correction changes some net and none goes
     * below zero; a refusal leaves everything as it was.
     */
    void calculate(PayrollRun run, String username, Instant at) {
        if (run.isApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_LOCKED");
        }
        PayPeriod period = PayPeriod.parse(run.getPeriod());
        RuleVersion version =
                rules.validOn(period.firstDay())
                        .orElseThrow(
                                () ->
                                        new ApiException(
                                                HttpStatus.UNPROCESSABLE_ENTITY,
                                                "NO_RULE_VERSION"));
        List<Salary> oldestFirst = salaries.findAllByOrderByValidFromDesc().reversed();
        Map<Employee, Before> befores = new LinkedHashMap<>();
        Map<Employee, com.paylens.payroll.engine.Payslip> results = new LinkedHashMap<>();
        for (Employee e : data.employeesOf(run)) {
            Before before = before(run, e);
            befores.put(e, before);
            results.put(
                    e,
                    PayrollEngine.calculate(month(run, e, before, oldestFirst, period), version));
        }
        refuseNegativeNets(results);
        if (results.entrySet().stream()
                .allMatch(
                        r ->
                                r.getValue().net().amount().compareTo(befores.get(r.getKey()).net)
                                        == 0)) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_NO_CHANGE");
        }
        payslips.deleteByRunId(run.getId());
        long ruleVersionId = rules.idOf(version.version());
        results.forEach(
                (e, result) -> {
                    Before before = befores.get(e);
                    calculation.store(
                            new Payslip(
                                            run.getId(),
                                            e.getId(),
                                            ruleVersionId,
                                            result.gross().amount(),
                                            result.net().amount(),
                                            result.employerCost().amount(),
                                            at,
                                            family(e, before))
                                    .asVersion(run.getCorrectionNo(), before.id),
                            result);
                });
        run.calculated();
        history.calculated(run, username, at, results.size());
    }

    void approve(PayrollRun run, String username, Instant at) {
        if (run.isApproved()) {
            throw new ApiException(HttpStatus.CONFLICT, "CORRECTION_LOCKED");
        }
        if (run.getStatus() != RunStatus.CALCULATED) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_CALCULATED");
        }
        run.approve(users.findByUsername(username).orElseThrow().getId(), at);
        history.approved(run, username, at);
    }

    private Before before(PayrollRun run, Employee e) {
        return jdbc
                .query(
                        """
                        SELECT p.id, p.net, p.employer_cost, p.marital_status, p.children
                        FROM payslip p JOIN payroll_run r ON r.id = p.run_id
                        WHERE r.period = ? AND r.status IN ('APPROVED', 'PAID')
                          AND p.employee_id = ?
                        ORDER BY p.version DESC LIMIT 1
                        """,
                        (rs, i) ->
                                new Before(
                                        rs.getLong("id"),
                                        rs.getBigDecimal("net"),
                                        rs.getBigDecimal("employer_cost"),
                                        rs.getString("marital_status"),
                                        (Integer) rs.getObject("children")),
                        run.getPeriod(),
                        e.getId())
                .stream()
                .findFirst()
                .orElseThrow(
                        () ->
                                new ApiException(
                                        HttpStatus.UNPROCESSABLE_ENTITY, "EMPLOYEE_NOT_IN_RUN"));
    }

    private EmployeeMonth month(
            PayrollRun run, Employee e, Before before, List<Salary> oldestFirst, PayPeriod period) {
        List<Salary> mine =
                oldestFirst.stream().filter(s -> s.getEmployeeId().equals(e.getId())).toList();
        Payslip.Family family = family(e, before);
        List<PayInput> inputs = new ArrayList<>();
        data.current(run, e.getId())
                .forEach((item, value) -> inputs.add(new PayInput(PayItem.valueOf(item), value)));
        return new EmployeeMonth(
                ReadinessCheck.segments(mine, e, period),
                period.lastDay().getDayOfMonth(),
                "HEAD_OF_HOUSEHOLD".equals(family.situation()),
                family.children(),
                inputs);
    }

    /** The month's family situation, kept on the payslip; today's only if it was never stored. */
    private static Payslip.Family family(Employee e, Before before) {
        if (before.maritalStatus != null && before.children != null) {
            return new Payslip.Family(before.maritalStatus, before.children);
        }
        FamilySituation now = e.familySituation();
        return new Payslip.Family(now.name(), e.getChildren());
    }

    private static void refuseNegativeNets(
            Map<Employee, com.paylens.payroll.engine.Payslip> results) {
        List<Map<String, String>> negative =
                results.entrySet().stream()
                        .filter(r -> r.getValue().net().isNegative())
                        .map(
                                r ->
                                        Map.of(
                                                "number", r.getKey().getNumber(),
                                                "fullName", r.getKey().fullName()))
                        .toList();
        if (!negative.isEmpty()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "NEGATIVE_NET", Map.of("employees", negative));
        }
    }
}
