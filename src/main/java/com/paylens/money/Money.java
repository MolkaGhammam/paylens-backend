package com.paylens.money;

import java.math.BigDecimal;
import java.math.MathContext;
import java.math.RoundingMode;
import java.util.Currency;
import java.util.Objects;

/**
 * An amount of Tunisian dinars, always held with exactly 3 decimals (millimes).
 *
 * <p>This class is the only place in Paylens that rounds money. Every method that can
 * produce more than 3 decimals (multiplication, division, percentages) rounds once, on
 * the way out, with {@link #ROUNDING}. See ADR 0003.
 */
public final class Money implements Comparable<Money> {

    public static final Currency TND = Currency.getInstance("TND");
    public static final int SCALE = 3;
    public static final RoundingMode ROUNDING = RoundingMode.HALF_UP;
    public static final Money ZERO = new Money(BigDecimal.ZERO);

    private final BigDecimal amount;

    private Money(BigDecimal raw) {
        this.amount = raw.setScale(SCALE, ROUNDING);
    }

    public static Money of(BigDecimal amount) {
        return new Money(Objects.requireNonNull(amount, "amount"));
    }

    public static Money of(String amount) {
        return new Money(new BigDecimal(Objects.requireNonNull(amount, "amount")));
    }

    public static Money of(long wholeDinars) {
        return new Money(BigDecimal.valueOf(wholeDinars));
    }

    public BigDecimal amount() {
        return amount;
    }

    public Currency currency() {
        return TND;
    }

    public Money plus(Money other) {
        return new Money(amount.add(other.amount));
    }

    public Money minus(Money other) {
        return new Money(amount.subtract(other.amount));
    }

    public Money negate() {
        return new Money(amount.negate());
    }

    /** Multiplies by a factor (for example 12 months) and rounds once. */
    public Money times(BigDecimal factor) {
        return new Money(amount.multiply(factor));
    }

    /** Applies a rate written as a percentage (9.68 means 9.68%) and rounds once. */
    public Money percent(BigDecimal ratePercent) {
        return new Money(amount.multiply(ratePercent).movePointLeft(2));
    }

    /** Divides by a divisor (for example 12 months) and rounds once. */
    public Money dividedBy(BigDecimal divisor) {
        return new Money(amount.divide(divisor, MathContext.DECIMAL128));
    }

    public Money min(Money other) {
        return compareTo(other) <= 0 ? this : other;
    }

    public Money max(Money other) {
        return compareTo(other) >= 0 ? this : other;
    }

    public boolean isZero() {
        return amount.signum() == 0;
    }

    public boolean isNegative() {
        return amount.signum() < 0;
    }

    @Override
    public int compareTo(Money other) {
        return amount.compareTo(other.amount);
    }

    @Override
    public boolean equals(Object other) {
        return other instanceof Money m && amount.equals(m.amount);
    }

    @Override
    public int hashCode() {
        return amount.hashCode();
    }

    /** Plain decimal text with 3 decimals, for example {@code 2161.884}. */
    @Override
    public String toString() {
        return amount.toPlainString();
    }
}
