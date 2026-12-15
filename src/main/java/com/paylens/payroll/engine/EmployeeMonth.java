package com.paylens.payroll.engine;

import com.paylens.money.Money;

public record EmployeeMonth(Money monthlyGross, boolean headOfHousehold, int children) {

    public EmployeeMonth {
        if (monthlyGross.isNegative() || monthlyGross.isZero()) {
            throw new IllegalArgumentException("Monthly gross must be above zero");
        }
        if (children < 0) {
            throw new IllegalArgumentException("Children cannot be negative");
        }
    }
}
