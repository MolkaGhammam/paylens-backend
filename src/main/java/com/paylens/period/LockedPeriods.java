package com.paylens.period;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Optional;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

/** Approved months are locked: nothing dated inside or before them may change. */
@Component
public class LockedPeriods {

    private final JdbcTemplate jdbc;
    private final Clock clock;

    LockedPeriods(JdbcTemplate jdbc, Clock clock) {
        this.jdbc = jdbc;
        this.clock = clock;
    }

    public Optional<PayPeriod> latestApproved() {
        return jdbc
                .query(
                        """
                        SELECT period_year, period_month FROM pay_period WHERE status = 'APPROVED'
                        ORDER BY period_year DESC, period_month DESC LIMIT 1
                        """,
                        (rs, i) -> new PayPeriod(rs.getInt(1), rs.getInt(2)))
                .stream()
                .findFirst();
    }

    public boolean isLocked(LocalDate day) {
        return latestApproved().map(p -> !day.isAfter(p.lastDay())).orElse(false);
    }

    /** The first day a new dated value can take effect. */
    public LocalDate firstOpenDay() {
        return latestApproved()
                .map(p -> p.next().firstDay())
                .orElseGet(() -> PayPeriod.of(LocalDate.now(clock)).firstDay());
    }
}
