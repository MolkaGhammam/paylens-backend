package com.paylens.payroll.run;

import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/** Opens December 2026, as Leila, so the demo starts on a draft run. Dev profile only. */
@Component
@Profile("dev")
@Order(2)
class DemoRuns implements ApplicationRunner {

    private static final String DECEMBER = "2026-12";

    private final PayrollRunRepository runs;
    private final RunService service;

    DemoRuns(PayrollRunRepository runs, RunService service) {
        this.runs = runs;
        this.service = service;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!runs.existsByPeriod(DECEMBER)) {
            service.open(DECEMBER, "leila@medina-co.tn");
        }
    }
}
