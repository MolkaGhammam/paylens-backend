package com.paylens.period;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/** A pay period is one calendar month, written {@code 2026-12}. See ADR 0004. */
public record PayPeriod(int year, int month) implements Comparable<PayPeriod> {

    private static final Pattern TEXT = Pattern.compile("^(\\d{4})-(0[1-9]|1[0-2])$");

    public PayPeriod {
        if (year < 2000 || year > 2999) {
            throw new IllegalArgumentException("Year out of range: " + year);
        }
        if (month < 1 || month > 12) {
            throw new IllegalArgumentException("Month out of range: " + month);
        }
    }

    public static PayPeriod parse(String text) {
        Matcher m = TEXT.matcher(text == null ? "" : text);
        if (!m.matches()) {
            throw new IllegalArgumentException("Pay period must look like 2026-12: " + text);
        }
        return new PayPeriod(Integer.parseInt(m.group(1)), Integer.parseInt(m.group(2)));
    }

    public static PayPeriod of(LocalDate date) {
        return new PayPeriod(date.getYear(), date.getMonthValue());
    }

    public LocalDate firstDay() {
        return LocalDate.of(year, month, 1);
    }

    public LocalDate lastDay() {
        return YearMonth.of(year, month).atEndOfMonth();
    }

    public boolean contains(LocalDate date) {
        return !date.isBefore(firstDay()) && !date.isAfter(lastDay());
    }

    public PayPeriod previous() {
        YearMonth ym = YearMonth.of(year, month).minusMonths(1);
        return new PayPeriod(ym.getYear(), ym.getMonthValue());
    }

    public PayPeriod next() {
        YearMonth ym = YearMonth.of(year, month).plusMonths(1);
        return new PayPeriod(ym.getYear(), ym.getMonthValue());
    }

    @Override
    public int compareTo(PayPeriod other) {
        return year != other.year ? Integer.compare(year, other.year) : Integer.compare(month, other.month);
    }

    @Override
    public String toString() {
        return String.format("%04d-%02d", year, month);
    }
}
