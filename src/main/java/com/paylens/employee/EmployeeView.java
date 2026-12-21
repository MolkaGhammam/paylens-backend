package com.paylens.employee;

import com.paylens.money.Money;
import java.time.LocalDate;
import java.util.List;

/**
 * An employee as HR sees it, full RIB included. Salaries come newest first; amounts are 3-decimal
 * strings.
 */
public record EmployeeView(
        String number,
        String fullName,
        LocalDate hireDate,
        LocalDate endDate,
        FamilySituation familySituation,
        Integer children,
        String jobTitle,
        String rib,
        SalaryView salary,
        List<SalaryRow> salaries) {

    public record SalaryView(String gross, LocalDate since, String previousGross) {}

    public record SalaryRow(String gross, LocalDate from) {}

    static EmployeeView of(Employee e, List<Salary> newestFirst) {
        return new EmployeeView(
                e.getNumber(),
                e.fullName(),
                e.getHireDate(),
                e.getEndDate(),
                e.familySituation(),
                e.getChildren(),
                e.getJobTitle(),
                e.getRib(),
                salary(newestFirst),
                newestFirst.stream().map(s -> new SalaryRow(amount(s), s.getValidFrom())).toList());
    }

    private static SalaryView salary(List<Salary> newestFirst) {
        if (newestFirst.isEmpty()) {
            return null;
        }
        Salary current = newestFirst.get(0);
        String previous = newestFirst.size() > 1 ? amount(newestFirst.get(1)) : null;
        return new SalaryView(amount(current), current.getValidFrom(), previous);
    }

    private static String amount(Salary salary) {
        return Money.of(salary.getMonthlyGross()).toString();
    }
}
