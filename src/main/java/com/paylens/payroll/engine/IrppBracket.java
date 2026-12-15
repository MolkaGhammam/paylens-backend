package com.paylens.payroll.engine;

import java.math.BigDecimal;

/** One step of the annual IRPP scale. The top bracket has no upper bound. */
public record IrppBracket(BigDecimal lowerBound, BigDecimal upperBound, BigDecimal rate) {

    boolean reaches(BigDecimal taxable) {
        return taxable.compareTo(lowerBound) > 0;
    }

    BigDecimal taxOn(BigDecimal taxable) {
        BigDecimal top = upperBound == null ? taxable : taxable.min(upperBound);
        return top.subtract(lowerBound).max(BigDecimal.ZERO).multiply(rate);
    }
}
