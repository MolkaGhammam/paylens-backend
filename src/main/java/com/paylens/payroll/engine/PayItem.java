package com.paylens.payroll.engine;

import com.paylens.payroll.engine.LineCode.Section;

/**
 * The fixed catalogue of monthly inputs (ADR-0009). The {@code pay_item} table holds the same rows
 * for the API; a test keeps the two equal.
 */
public enum PayItem {
    BONUS(Section.EARNINGS, Unit.AMOUNT, true),
    OVERTIME(Section.EARNINGS, Unit.HOURS, true),
    UNPAID_ABSENCE(Section.EARNINGS, Unit.DAYS, true),
    EXPENSE_REIMBURSEMENT(Section.AFTER_TAX, Unit.AMOUNT, false),
    SALARY_ADVANCE(Section.AFTER_TAX, Unit.AMOUNT, false);

    public enum Unit {
        AMOUNT,
        HOURS,
        DAYS
    }

    private final Section section;
    private final Unit unit;
    private final boolean oneOff;

    PayItem(Section section, Unit unit, boolean oneOff) {
        this.section = section;
        this.unit = unit;
        this.oneOff = oneOff;
    }

    public Section section() {
        return section;
    }

    public Unit unit() {
        return unit;
    }

    /** Earnings items change gross, so CNSS and tax; they are taxed once, as a one-off. */
    public boolean changesGross() {
        return section == Section.EARNINGS;
    }

    public boolean oneOff() {
        return oneOff;
    }

    public LineCode line() {
        return LineCode.valueOf(name());
    }
}
