package com.paylens.payroll.engine;

import com.paylens.money.Money;
import java.util.List;

public record Payslip(
        String ruleVersion, Money gross, Money net, Money employerCost, List<PayslipLine> lines) {

    public Payslip {
        lines = List.copyOf(lines);
    }

    public PayslipLine line(LineCode code) {
        return lines.stream()
                .filter(line -> line.code() == code)
                .findFirst()
                .orElseThrow(() -> new IllegalArgumentException("No line " + code));
    }

    public Money amount(LineCode code) {
        return line(code).amount();
    }
}
