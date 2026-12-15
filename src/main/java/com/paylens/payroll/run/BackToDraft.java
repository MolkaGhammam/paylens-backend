package com.paylens.payroll.run;

import com.paylens.employee.EmployeeChanged;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Results calculated before an employee change no longer hold: the run must be calculated again.
 */
@Component
class BackToDraft {

    private final PayrollRunRepository runs;
    private final RunCalculation calculation;

    BackToDraft(PayrollRunRepository runs, RunCalculation calculation) {
        this.runs = runs;
        this.calculation = calculation;
    }

    @EventListener
    void on(EmployeeChanged event) {
        runs.findAllByStatus(RunStatus.CALCULATED).forEach(calculation::discard);
    }
}
