package com.paylens.payroll.engine;

import java.math.BigDecimal;

/** One monthly input: TND for amounts, hours or days otherwise. */
public record PayInput(PayItem item, BigDecimal value) {

    public PayInput {
        if (value.signum() <= 0) {
            throw new IllegalArgumentException("An input is above zero");
        }
    }
}
