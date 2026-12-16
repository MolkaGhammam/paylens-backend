package com.paylens.payroll.engine;

import com.paylens.money.Money;
import java.util.List;

/** What the engine needs about one employee for one month: salary segments and family. */
public record EmployeeMonth(
        List<Segment> segments, int daysInMonth, boolean headOfHousehold, int children) {

    public EmployeeMonth {
        segments = List.copyOf(segments);
        if (segments.isEmpty()) {
            throw new IllegalArgumentException("At least one salary segment");
        }
        if (segments.stream().mapToInt(Segment::days).sum() > daysInMonth) {
            throw new IllegalArgumentException("More days paid than days in the month");
        }
        if (children < 0) {
            throw new IllegalArgumentException("Children cannot be negative");
        }
    }

    /** A full month on one salary. */
    public EmployeeMonth(Money monthlyGross, boolean headOfHousehold, int children) {
        this(List.of(new Segment(null, null, monthlyGross, 30)), 30, headOfHousehold, children);
    }

    /** Overtime and absence use the salary of the first day employed. */
    public Money firstSalary() {
        return segments.getFirst().salary();
    }

    public int daysPaid() {
        return segments.stream().mapToInt(Segment::days).sum();
    }
}
