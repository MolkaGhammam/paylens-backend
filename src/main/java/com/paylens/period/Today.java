package com.paylens.period;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

/**
 * Today in Tunis, for payments and corrections. The demo story happens in early 2027, so the dev
 * profile sets {@code paylens.demo.today}: the date moves there and the time of day stays real.
 */
@Component
public class Today {

    private static final ZoneId TUNIS = ZoneId.of("Africa/Tunis");

    private final Clock clock;
    private final LocalDate demoToday;

    Today(Clock clock, @Value("${paylens.demo.today:}") String demoToday) {
        this.clock = clock;
        this.demoToday = demoToday.isBlank() ? null : LocalDate.parse(demoToday);
    }

    public Instant now() {
        Instant real = Instant.now(clock);
        if (demoToday == null) {
            return real;
        }
        return demoToday.atTime(real.atZone(TUNIS).toLocalTime()).atZone(TUNIS).toInstant();
    }

    public LocalDate date() {
        return dateOf(now());
    }

    public static LocalDate dateOf(Instant at) {
        return at.atZone(TUNIS).toLocalDate();
    }
}
