package com.paylens.payroll.run;

import com.paylens.employee.Employee;
import com.paylens.employee.EmployeeRepository;
import com.paylens.employee.Salary;
import com.paylens.employee.SalaryRepository;
import com.paylens.inputs.PayInputs;
import com.paylens.money.Money;
import com.paylens.payroll.engine.PayInput;
import com.paylens.payroll.engine.Segment;
import com.paylens.period.PayPeriod;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.springframework.stereotype.Component;

/**
 * Who a run pays and whether each person can be calculated: active in the period, with a salary on
 * their first day employed in it and a family situation.
 */
@Component
public class ReadinessCheck {

    enum Status {
        READY,
        SALARY_MISSING,
        FAMILY_SITUATION_MISSING
    }

    /** inputs are the item codes HR entered; joinedOn and leavesOn only when inside the period. */
    record Person(
            String number,
            String fullName,
            String gross,
            Status status,
            List<String> inputs,
            LocalDate joinedOn,
            LocalDate leavesOn) {}

    /**
     * segments split the days employed by salary; empty when no salary is valid on the first of
     * them.
     */
    record Entry(Employee employee, List<Segment> segments, Status status, List<PayInput> inputs) {

        Person person(PayPeriod p) {
            String gross = segments.isEmpty() ? null : segments.getFirst().salary().toString();
            LocalDate end = employee.getEndDate();
            return new Person(
                    employee.getNumber(),
                    employee.fullName(),
                    gross,
                    status,
                    inputs.stream().map(i -> i.item().name()).sorted().toList(),
                    p.contains(employee.getHireDate()) ? employee.getHireDate() : null,
                    end != null && p.contains(end) ? end : null);
        }
    }

    private final EmployeeRepository employees;
    private final SalaryRepository salaries;
    private final PayInputs inputs;

    ReadinessCheck(EmployeeRepository employees, SalaryRepository salaries, PayInputs inputs) {
        this.employees = employees;
        this.salaries = salaries;
        this.inputs = inputs;
    }

    List<Person> check(PayPeriod period) {
        return entries(period).stream().map(e -> e.person(period)).toList();
    }

    List<Entry> entries(PayPeriod period) {
        List<Salary> newestFirst = salaries.findAllByOrderByValidFromDesc();
        Map<Long, List<PayInput>> entered = inputs.forEngine(period);
        return employees.findAllByOrderByNumber().stream()
                .filter(e -> e.isActiveIn(period))
                .map(
                        e ->
                                entry(
                                        e,
                                        segments(mine(newestFirst, e), e, period),
                                        entered.getOrDefault(e.getId(), List.of())))
                .toList();
    }

    private static List<Salary> mine(List<Salary> newestFirst, Employee e) {
        return newestFirst.reversed().stream()
                .filter(s -> s.getEmployeeId().equals(e.getId()))
                .toList();
    }

    /** One segment per salary in force during the days employed, oldest first. */
    public static List<Segment> segments(List<Salary> oldestFirst, Employee e, PayPeriod p) {
        LocalDate start = later(e.getHireDate(), p.firstDay());
        LocalDate end = e.getEndDate() == null ? p.lastDay() : earlier(e.getEndDate(), p.lastDay());
        List<Segment> segments = new ArrayList<>();
        Salary current = null;
        LocalDate from = start;
        for (Salary s : oldestFirst) {
            LocalDate starts = s.getValidFrom();
            if (starts.isAfter(end)) {
                break;
            }
            if (starts.isAfter(start)) {
                if (current == null) {
                    return List.of();
                }
                segments.add(Segment.of(from, starts.minusDays(1), money(current)));
                from = starts;
            }
            current = s;
        }
        if (current == null) {
            return List.of();
        }
        segments.add(Segment.of(from, end, money(current)));
        return segments;
    }

    private static Money money(Salary s) {
        return Money.of(s.getMonthlyGross());
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }

    private static LocalDate earlier(LocalDate a, LocalDate b) {
        return a.isBefore(b) ? a : b;
    }

    private static Entry entry(Employee e, List<Segment> segments, List<PayInput> inputs) {
        Status status =
                segments.isEmpty()
                        ? Status.SALARY_MISSING
                        : e.familySituation() == null
                                ? Status.FAMILY_SITUATION_MISSING
                                : Status.READY;
        return new Entry(e, segments, status, inputs);
    }
}
