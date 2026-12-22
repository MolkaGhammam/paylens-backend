package com.paylens.payroll.run;

import com.paylens.api.ApiException;
import com.paylens.employee.Employee;
import com.paylens.employee.FamilySituation;
import com.paylens.payroll.engine.EmployeeMonth;
import com.paylens.payroll.engine.PayrollEngine;
import com.paylens.payroll.engine.RuleVersion;
import com.paylens.payroll.run.ReadinessCheck.Entry;
import com.paylens.payroll.run.ReadinessCheck.Status;
import com.paylens.payslip.Payslip;
import com.paylens.payslip.PayslipLine;
import com.paylens.payslip.PayslipLineRepository;
import com.paylens.payslip.PayslipRepository;
import com.paylens.period.PayPeriod;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Runs the engine for everyone a run pays and stores the result, replacing any earlier one. */
@Component
public class RunCalculation {

    private final ReadinessCheck readiness;
    private final PayslipRepository payslips;
    private final PayslipLineRepository lines;

    RunCalculation(
            ReadinessCheck readiness, PayslipRepository payslips, PayslipLineRepository lines) {
        this.readiness = readiness;
        this.payslips = payslips;
        this.lines = lines;
    }

    /**
     * Calculates everyone first and saves only if every net is zero or more: a negative net refuses
     * the whole run and names who, and nothing changes.
     */
    void calculate(PayrollRun run, RuleVersion rules, long ruleVersionId, Instant now) {
        PayPeriod period = PayPeriod.parse(run.getPeriod());
        List<Entry> entries = readiness.entries(period);
        if (entries.isEmpty() || entries.stream().anyMatch(e -> e.status() != Status.READY)) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_READY");
        }
        Map<Entry, com.paylens.payroll.engine.Payslip> results = new LinkedHashMap<>();
        entries.forEach(e -> results.put(e, PayrollEngine.calculate(month(e, period), rules)));
        refuseNegativeNets(results);
        payslips.deleteByRunId(run.getId());
        results.forEach((entry, result) -> save(run, entry, result, ruleVersionId, now));
        run.calculated();
    }

    private static void refuseNegativeNets(Map<Entry, com.paylens.payroll.engine.Payslip> results) {
        List<Map<String, String>> negative =
                results.entrySet().stream()
                        .filter(r -> r.getValue().net().isNegative())
                        .map(
                                r ->
                                        Map.of(
                                                "number", r.getKey().employee().getNumber(),
                                                "fullName", r.getKey().employee().fullName()))
                        .toList();
        if (!negative.isEmpty()) {
            throw new ApiException(
                    HttpStatus.UNPROCESSABLE_ENTITY, "NEGATIVE_NET", Map.of("employees", negative));
        }
    }

    private void save(
            PayrollRun run,
            Entry entry,
            com.paylens.payroll.engine.Payslip result,
            long ruleVersionId,
            Instant now) {
        store(
                new Payslip(
                        run.getId(),
                        entry.employee().getId(),
                        ruleVersionId,
                        result.gross().amount(),
                        result.net().amount(),
                        result.employerCost().amount(),
                        now,
                        new Payslip.Family(
                                entry.employee().familySituation().name(),
                                entry.employee().getChildren())),
                result);
    }

    /** Saves a payslip with the lines the engine produced for it. */
    public void store(Payslip unsaved, com.paylens.payroll.engine.Payslip result) {
        Payslip payslip = payslips.save(unsaved);
        int position = 0;
        for (var line : result.lines()) {
            lines.save(
                    new PayslipLine(
                            payslip.getId(),
                            position++,
                            line.code().name(),
                            line.code().section().name(),
                            line.amount().amount(),
                            exact(line.inputs())));
        }
    }

    /** Numbers are stored as decimal strings: a JSON number may be read back as a double. */
    @SuppressWarnings("unchecked")
    private static <T> T exact(T value) {
        Object result =
                switch (value) {
                    case BigDecimal d -> d.toPlainString();
                    case Map<?, ?> m -> {
                        Map<String, Object> copy = new TreeMap<>();
                        m.forEach((k, v) -> copy.put((String) k, exact(v)));
                        yield copy;
                    }
                    case List<?> l -> l.stream().map(RunCalculation::exact).toList();
                    default -> value;
                };
        return (T) result;
    }

    void discard(PayrollRun run) {
        payslips.deleteByRunId(run.getId());
        run.backToDraft();
    }

    private static EmployeeMonth month(Entry entry, PayPeriod period) {
        Employee e = entry.employee();
        return new EmployeeMonth(
                entry.segments(),
                period.lastDay().getDayOfMonth(),
                e.familySituation() == FamilySituation.HEAD_OF_HOUSEHOLD,
                e.getChildren(),
                entry.inputs());
    }
}
