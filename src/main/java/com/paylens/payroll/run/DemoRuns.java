package com.paylens.payroll.run;

import com.paylens.employee.EmployeeForms.EmployeeChanges;
import com.paylens.employee.EmployeeService;
import com.paylens.employee.EmployeeView;
import com.paylens.employee.FamilySituation;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneId;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * The demo story, through the real services and at the story's own dates: October and November 2026
 * calculated and approved by Leila, December opened as a draft. Dev profile only.
 */
@Component
@Profile("dev")
@Order(2)
class DemoRuns implements ApplicationRunner {

    private static final String LEILA = "leila@medina-co.tn";
    private static final String SARRA = "0031";
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    private record Month(String period, String opened, String calculated, String approved) {}

    private static final Month[] PAST = {
        new Month("2026-10", "2026-10-21T09:00", "2026-10-27T15:05", "2026-10-28T10:00"),
        new Month("2026-11", "2026-11-24T09:10", "2026-11-26T11:30", "2026-11-27T10:20"),
    };

    private final PayrollRunRepository runs;
    private final RunService service;
    private final EmployeeService employees;

    DemoRuns(PayrollRunRepository runs, RunService service, EmployeeService employees) {
        this.runs = runs;
        this.service = service;
        this.employees = employees;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!runs.existsByPeriod(PAST[0].period())) {
            payPastMonths();
        }
        if (!runs.existsByPeriod("2026-12")) {
            service.open("2026-12", LEILA, at("2026-12-21T09:00"));
        }
    }

    /**
     * October and November paid Sarra as single. Her family record is missing again in December, so
     * it is filled in only for those two months: that keeps the demo's one employee to fix.
     */
    private void payPastMonths() {
        EmployeeView sarra = employees.get(SARRA);
        boolean familyMissing = sarra.familySituation() == null;
        if (familyMissing) {
            setFamily(sarra, FamilySituation.SINGLE, 0);
        }
        for (Month m : PAST) {
            service.open(m.period(), LEILA, at(m.opened()));
            service.calculate(m.period(), LEILA, at(m.calculated()));
            service.approve(m.period(), LEILA, at(m.approved()));
        }
        if (familyMissing) {
            setFamily(sarra, null, null);
        }
    }

    private void setFamily(EmployeeView e, FamilySituation situation, Integer children) {
        employees.update(
                e.number(),
                new EmployeeChanges(e.fullName(), e.hireDate(), situation, children),
                LEILA);
    }

    private static Instant at(String tunisTime) {
        return LocalDateTime.parse(tunisTime).atZone(TUNIS).toInstant();
    }
}
