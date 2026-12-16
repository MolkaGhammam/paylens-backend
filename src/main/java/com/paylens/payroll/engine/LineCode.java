package com.paylens.payroll.engine;

public enum LineCode {
    BASE_SALARY(Section.EARNINGS),
    BONUS(Section.EARNINGS),
    OVERTIME(Section.EARNINGS),
    UNPAID_ABSENCE(Section.EARNINGS),
    CNSS_EMPLOYEE(Section.DEDUCTIONS),
    IRPP(Section.DEDUCTIONS),
    CSS(Section.DEDUCTIONS),
    EXPENSE_REIMBURSEMENT(Section.AFTER_TAX),
    SALARY_ADVANCE(Section.AFTER_TAX),
    NET_PAY(Section.NET),
    CNSS_EMPLOYER(Section.EMPLOYER),
    EMPLOYER_COST(Section.EMPLOYER);

    public enum Section {
        EARNINGS,
        DEDUCTIONS,
        AFTER_TAX,
        NET,
        EMPLOYER
    }

    private final Section section;

    LineCode(Section section) {
        this.section = section;
    }

    public Section section() {
        return section;
    }
}
