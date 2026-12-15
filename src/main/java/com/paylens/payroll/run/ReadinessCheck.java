package com.paylens.payroll.run;

import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.employee.Salary;
import com.paylens.employee.SalaryRepository;
import com.paylens.money.Money;
import com.paylens.period.PayPeriod;
import java.util.List;
import java.util.Optional;
import org.springframework.stereotype.Component;

/**
 * Who a run pays and whether each person can be calculated: active in the period, with a salary on
 * its first day and a family situation.
 */
@Component
class ReadinessCheck {

    enum Status {
        READY,
        SALARY_MISSING,
        FAMILY_SITUATION_MISSING
    }

    record Person(String number, String fullName, String gross, Status status) {}

    private final EmployeeRepository employees;
    private final SalaryRepository salaries;

    ReadinessCheck(EmployeeRepository employees, SalaryRepository salaries) {
        this.employees = employees;
        this.salaries = salaries;
    }

    List<Person> check(PayPeriod period) {
        List<Salary> newestFirst = salaries.findAllByOrderByValidFromDesc();
        return employees.findAllByOrderByNumber().stream()
                .filter(e -> e.isActiveIn(period))
                .map(e -> person(e, salaryOn(newestFirst, e, period)))
                .toList();
    }

    private static Optional<Salary> salaryOn(List<Salary> newestFirst, Employee e, PayPeriod p) {
        return newestFirst.stream()
                .filter(s -> s.getEmployeeId().equals(e.getId()))
                .filter(s -> !s.getValidFrom().isAfter(p.firstDay()))
                .findFirst();
    }

    private static Person person(Employee e, Optional<Salary> salary) {
        Status status =
                salary.isEmpty()
                        ? Status.SALARY_MISSING
                        : e.familySituation() == null
                                ? Status.FAMILY_SITUATION_MISSING
                                : Status.READY;
        String gross = salary.map(s -> Money.of(s.getMonthlyGross()).toString()).orElse(null);
        return new Person(e.getNumber(), e.fullName(), gross, status);
    }
}
