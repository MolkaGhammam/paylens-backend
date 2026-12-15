package com.paylens.payslip;

import java.math.BigDecimal;

public record RunTotals(
        long headcount, BigDecimal gross, BigDecimal net, BigDecimal employerCost) {}
