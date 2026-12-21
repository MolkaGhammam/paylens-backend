package com.paylens.payroll.run;

import com.paylens.employee.EmployeeChanged;
import com.paylens.inputs.InputsChanged;
import com.paylens.payroll.run.RunEvent.Type;
import java.util.HashMap;
import java.util.Map;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Results calculated before an employee or input change no longer hold: the run must be calculated
 * again.
 */
@Component
class BackToDraft {

    private final PayrollRunRepository runs;
    private final RunCalculation calculation;
    private final RunHistory history;

    BackToDraft(PayrollRunRepository runs, RunCalculation calculation, RunHistory history) {
        this.runs = runs;
        this.calculation = calculation;
        this.history = history;
    }

    @EventListener
    void on(EmployeeChanged event) {
        Map<String, Object> change = new HashMap<>();
        change.put("employeeName", event.fullName());
        if (event.to() != null) {
            change.put("from", event.from());
            change.put("to", event.to());
        }
        for (PayrollRun run : runs.findAllByKindAndStatus(RunKind.REGULAR, RunStatus.CALCULATED)) {
            calculation.discard(run);
            history.record(run, Type.BACK_TO_DRAFT, event.by(), event.at(), change);
        }
    }

    @EventListener
    void on(InputsChanged event) {
        runs.findRegular(event.period())
                .filter(run -> run.getStatus() == RunStatus.CALCULATED)
                .ifPresent(
                        run -> {
                            calculation.discard(run);
                            history.record(
                                    run,
                                    Type.INPUTS_CHANGED,
                                    event.by(),
                                    event.at(),
                                    Map.of(
                                            "employeeName", event.employeeName(),
                                            "item", event.item()));
                        });
    }
}
