package com.paylens.payroll.run;

import com.paylens.api.ApiException;
import com.paylens.employee.Employee;
import com.paylens.employee.FamilySituation;
import com.paylens.money.Money;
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
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

/** Runs the engine for everyone a run pays and stores the result, replacing any earlier one. */
@Component
class RunCalculation {

    private final ReadinessCheck readiness;
    private final PayslipRepository payslips;
    private final PayslipLineRepository lines;
    private final Clock clock;

    RunCalculation(
            ReadinessCheck readiness,
            PayslipRepository payslips,
            PayslipLineRepository lines,
            Clock clock) {
        this.readiness = readiness;
        this.payslips = payslips;
        this.lines = lines;
        this.clock = clock;
    }

    void calculate(PayrollRun run, RuleVersion rules, long ruleVersionId) {
        List<Entry> entries = readiness.entries(PayPeriod.parse(run.getPeriod()));
        if (entries.isEmpty() || entries.stream().anyMatch(e -> e.status() != Status.READY)) {
            throw new ApiException(HttpStatus.CONFLICT, "RUN_NOT_READY");
        }
        payslips.deleteByRunId(run.getId());
        Instant now = Instant.now(clock);
        for (Entry entry : entries) {
            var result = PayrollEngine.calculate(month(entry), rules);
            Payslip payslip =
                    payslips.save(
                            new Payslip(
                                    run.getId(),
                                    entry.employee().getId(),
                                    ruleVersionId,
                                    result.gross().amount(),
                                    result.net().amount(),
                                    result.employerCost().amount(),
                                    now));
            int position = 0;
            for (var line : result.lines()) {
                lines.save(
                        new PayslipLine(
                                payslip.getId(),
                                position++,
                                line.code().name(),
                                line.code().section().name(),
                                line.amount().amount(),
                                line.inputs()));
            }
        }
        run.calculated();
    }

    void discard(PayrollRun run) {
        payslips.deleteByRunId(run.getId());
        run.backToDraft();
    }

    private static EmployeeMonth month(Entry entry) {
        Employee e = entry.employee();
        return new EmployeeMonth(
                Money.of(entry.salary().getMonthlyGross()),
                e.familySituation() == FamilySituation.HEAD_OF_HOUSEHOLD,
                e.getChildren());
    }
}
