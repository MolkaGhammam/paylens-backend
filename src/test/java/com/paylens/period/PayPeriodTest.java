package com.paylens.period;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import org.junit.jupiter.api.Test;

class PayPeriodTest {

    @Test
    void parsesAndPrintsYearMonth() {
        PayPeriod period = PayPeriod.parse("2026-12");
        assertThat(period.year()).isEqualTo(2026);
        assertThat(period.month()).isEqualTo(12);
        assertThat(period).hasToString("2026-12");
        assertThat(new PayPeriod(2026, 3)).hasToString("2026-03");
    }

    @Test
    void rejectsBadText() {
        for (String bad :
                new String[] {
                    "2026-13", "2026-00", "2026-1", "26-12", "2026/12", "", "December 2026"
                }) {
            assertThatThrownBy(() -> PayPeriod.parse(bad))
                    .isInstanceOf(IllegalArgumentException.class);
        }
        assertThatThrownBy(() -> PayPeriod.parse(null))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void rejectsBadNumbers() {
        assertThatThrownBy(() -> new PayPeriod(2026, 0))
                .isInstanceOf(IllegalArgumentException.class);
        assertThatThrownBy(() -> new PayPeriod(1999, 5))
                .isInstanceOf(IllegalArgumentException.class);
    }

    @Test
    void knowsItsFirstAndLastDay() {
        PayPeriod february = PayPeriod.parse("2028-02");
        assertThat(february.firstDay()).isEqualTo(LocalDate.of(2028, 2, 1));
        assertThat(february.lastDay()).isEqualTo(LocalDate.of(2028, 2, 29));
        assertThat(PayPeriod.parse("2026-12").lastDay()).isEqualTo(LocalDate.of(2026, 12, 31));
    }

    @Test
    void containsDatesInsideTheMonthOnly() {
        PayPeriod december = PayPeriod.parse("2026-12");
        assertThat(december.contains(LocalDate.of(2026, 12, 30))).isTrue();
        assertThat(december.contains(LocalDate.of(2026, 11, 30))).isFalse();
        assertThat(december.contains(LocalDate.of(2027, 1, 1))).isFalse();
        assertThat(PayPeriod.of(LocalDate.of(2026, 12, 30))).isEqualTo(december);
    }

    @Test
    void movesAcrossYearBoundaries() {
        assertThat(PayPeriod.parse("2026-12").next()).hasToString("2027-01");
        assertThat(PayPeriod.parse("2027-01").previous()).hasToString("2026-12");
        assertThat(PayPeriod.parse("2026-12").previous()).hasToString("2026-11");
    }

    @Test
    void ordersChronologically() {
        assertThat(PayPeriod.parse("2026-11")).isLessThan(PayPeriod.parse("2026-12"));
        assertThat(PayPeriod.parse("2027-01")).isGreaterThan(PayPeriod.parse("2026-12"));
    }
}
