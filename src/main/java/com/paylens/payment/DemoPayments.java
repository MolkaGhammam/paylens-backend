package com.paylens.payment;

import com.paylens.payroll.run.PayrollRunRepository;
import com.paylens.payroll.run.RunKind;
import com.paylens.payroll.run.RunStatus;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;

/**
 * The demo story pays each approved month up to {@code paylens.demo.paid-until} on its last day:
 * Leila writes the bank file in the morning and records the payment in the afternoon. Empty pays
 * nothing, as in tests. Dev profile only, after the runs are seeded.
 */
@Component
@Profile("dev")
@Order(3)
class DemoPayments implements ApplicationRunner {

    private static final String LEILA = "leila@medina-co.tn";
    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    private final PayrollRunRepository runs;
    private final PaymentService payments;
    private final YearMonth paidUntil;

    DemoPayments(
            PayrollRunRepository runs,
            PaymentService payments,
            @Value("${paylens.demo.paid-until:}") String paidUntil) {
        this.runs = runs;
        this.payments = payments;
        this.paidUntil = paidUntil.isBlank() ? null : YearMonth.parse(paidUntil);
    }

    @Override
    public void run(ApplicationArguments args) {
        if (paidUntil == null) {
            return;
        }
        runs.findAllByKindAndStatus(RunKind.REGULAR, RunStatus.APPROVED).stream()
                .map(run -> YearMonth.parse(run.getPeriod()))
                .filter(month -> !month.isAfter(paidUntil))
                .sorted()
                .forEach(this::pay);
    }

    private void pay(YearMonth month) {
        LocalDate day = month.atEndOfMonth();
        payments.file(month.toString(), LEILA, day.atTime(9, 30).atZone(TUNIS).toInstant());
        payments.pay(month.toString(), day, LEILA, day.atTime(15, 0).atZone(TUNIS).toInstant());
    }
}
