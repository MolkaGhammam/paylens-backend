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

    /** salary is null when none is valid on the first day of the period. */
    record Entry(Employee employee, Salary salary, Status status) {

        Person person() {
            String gross = salary == null ? null : Money.of(salary.getMonthlyGross()).toString();
            return new Person(employee.getNumber(), employee.fullName(), gross, status);
        }
    }

    private final EmployeeRepository employees;
    private final SalaryRepository salaries;

    ReadinessCheck(EmployeeRepository employees, SalaryRepository salaries) {
        this.employees = employees;
        this.salaries = salaries;
    }

    List<Person> check(PayPeriod period) {
        return entries(period).stream().map(Entry::person).toList();
    }

    List<Entry> entries(PayPeriod period) {
        List<Salary> newestFirst = salaries.findAllByOrderByValidFromDesc();
        return employees.findAllByOrderByNumber().stream()
                .filter(e -> e.isActiveIn(period))
                .map(e -> entry(e, salaryOn(newestFirst, e, period)))
                .toList();
    }

    private static Optional<Salary> salaryOn(List<Salary> newestFirst, Employee e, PayPeriod p) {
        return newestFirst.stream()
                .filter(s -> s.getEmployeeId().equals(e.getId()))
                .filter(s -> !s.getValidFrom().isAfter(p.firstDay()))
                .findFirst();
    }

    private static Entry entry(Employee e, Optional<Salary> salary) {
        Status status =
                salary.isEmpty()
                        ? Status.SALARY_MISSING
                        : e.familySituation() == null
                                ? Status.FAMILY_SITUATION_MISSING
                                : Status.READY;
        return new Entry(e, salary.orElse(null), status);
    }
}
