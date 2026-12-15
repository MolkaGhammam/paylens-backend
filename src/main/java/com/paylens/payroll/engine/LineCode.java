package com.paylens.payroll.engine;

public enum LineCode {
    BASE_SALARY(Section.EARNINGS),
    CNSS_EMPLOYEE(Section.DEDUCTIONS),
    IRPP(Section.DEDUCTIONS),
    CSS(Section.DEDUCTIONS),
    NET_PAY(Section.NET),
    CNSS_EMPLOYER(Section.EMPLOYER),
    EMPLOYER_COST(Section.EMPLOYER);

    public enum Section {
        EARNINGS,
        DEDUCTIONS,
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
