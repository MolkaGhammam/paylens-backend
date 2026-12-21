package com.paylens.payroll.run;

import com.paylens.employee.EmployeeForms.EmployeeChanges;
import com.paylens.employee.EmployeeService;
import com.paylens.employee.EmployeeView;
import com.paylens.employee.FamilySituation;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * The demo story, through the real services and at the story's own dates: October and November 2026
 * calculated and approved by Leila, December opened. With {@code paylens.demo.approved-until} at
 * 2026-12, HR fixes Sarra's family and December is calculated and approved too, so the demo starts
 * on January 2027. Tests keep December open (2026-11). Dev profile only.
 */
@Component
@Profile("dev")
@Order(2)
class DemoRuns implements ApplicationRunner {

    private static final String LEILA = "leila@medina-co.tn";
    private static final String KARIM = "karim@medina-co.tn";
    private static final String SARRA = "0031";
    private static final String AMIRA = "0042";
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    private final PayrollRunRepository runs;
    private final RunService service;
    private final EmployeeService employees;
    private final YearMonth approvedUntil;

    DemoRuns(
            PayrollRunRepository runs,
            RunService service,
            EmployeeService employees,
            @Value("${paylens.demo.approved-until:2026-12}") String approvedUntil) {
        this.runs = runs;
        this.service = service;
        this.employees = employees;
        this.approvedUntil = YearMonth.parse(approvedUntil);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!runs.existsByPeriod("2026-10")) {
            payPastMonths();
        }
        if (!runs.existsByPeriod("2026-12")) {
            service.open("2026-12", LEILA, at("2026-12-21T09:00"));
        }
        boolean decemberOpen =
                runs.findByPeriod("2026-12").orElseThrow().getStatus() != RunStatus.APPROVED;
        if (decemberOpen && !approvedUntil.isBefore(YearMonth.of(2026, 12))) {
            payDecember();
        }
    }

    /** Karim fills in Sarra's family, then Leila calculates and approves December. */
    private void payDecember() {
        EmployeeView sarra = employees.get(SARRA);
        if (sarra.familySituation() == null) {
            setFamily(sarra, FamilySituation.SINGLE, 0);
        }
        service.calculate("2026-12", LEILA, at("2026-12-30T15:05"));
        service.approve("2026-12", LEILA, at("2026-12-30T15:20"));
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

        service.open("2026-10", LEILA, at("2026-10-21T09:00"));
        service.calculate("2026-10", LEILA, at("2026-10-27T15:05"));
        service.approve("2026-10", LEILA, at("2026-10-28T10:00"));

        // November was first calculated with Amira's old salary; HR then recorded her raise,
        // which sent the run back to draft until Leila calculated it again.
        employees.changeSalary(AMIRA, "2800.000", KARIM, at("2026-11-24T09:00"));
        service.open("2026-11", LEILA, at("2026-11-24T09:10"));
        service.calculate("2026-11", LEILA, at("2026-11-25T16:02"));
        employees.changeSalary(AMIRA, "3000.000", KARIM, at("2026-11-26T10:45"));
        service.calculate("2026-11", LEILA, at("2026-11-26T11:30"));
        service.approve("2026-11", LEILA, at("2026-11-27T10:20"));

        if (familyMissing) {
            setFamily(sarra, null, null);
        }
    }

    private void setFamily(EmployeeView e, FamilySituation situation, Integer children) {
        employees.update(
                e.number(),
                new EmployeeChanges(e.fullName(), e.hireDate(), situation, children, null),
                KARIM);
    }

    private static Instant at(String tunisTime) {
        return LocalDateTime.parse(tunisTime).atZone(TUNIS).toInstant();
    }
}
