package com.paylens.payroll.engine;

import com.paylens.money.Money;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/** One salary over consecutive calendar days of the month. Dates are only kept for "Why?". */
public record Segment(LocalDate from, LocalDate to, Money salary, int days) {

    public Segment {
        if (salary.isNegative() || salary.isZero()) {
            throw new IllegalArgumentException("Monthly gross must be above zero");
        }
        if (days < 1) {
            throw new IllegalArgumentException("A segment has at least one day");
        }
    }

    public static Segment of(LocalDate from, LocalDate to, Money salary) {
        return new Segment(from, to, salary, (int) ChronoUnit.DAYS.between(from, to) + 1);
    }
}
