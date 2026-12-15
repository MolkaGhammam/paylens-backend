package com.paylens.payroll.engine;

import com.paylens.money.Money;
import java.util.Map;

/** A payslip line with the values it was calculated from, kept so "Why?" never recalculates. */
public record PayslipLine(LineCode code, Money amount, Map<String, Object> inputs) {

    public PayslipLine {
        inputs = Map.copyOf(inputs);
    }
}
