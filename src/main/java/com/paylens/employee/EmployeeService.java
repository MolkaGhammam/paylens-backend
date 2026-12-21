package com.paylens.employee;

import com.paylens.api.ApiException;
import com.paylens.employee.EmployeeForms.EmployeeChanges;
import com.paylens.employee.EmployeeForms.NewEmployee;
import com.paylens.money.Money;
import com.paylens.payment.Rib;
import com.paylens.period.LockedPeriods;
import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class EmployeeService {

    private static final Pattern GROSS = Pattern.compile("^\\d{1,12}(\\.\\d{1,3})?$");

    private final EmployeeRepository employees;
    private final SalaryRepository salaries;
    private final LockedPeriods locked;
    private final ApplicationEventPublisher events;
    private final Clock clock;

    EmployeeService(
            EmployeeRepository employees,
            SalaryRepository salaries,
            LockedPeriods locked,
            ApplicationEventPublisher events,
            Clock clock) {
        this.employees = employees;
        this.salaries = salaries;
        this.locked = locked;
        this.events = events;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public List<EmployeeView> list() {
        Map<Long, List<Salary>> byEmployee =
                salaries.findAllByOrderByValidFromDesc().stream()
                        .collect(Collectors.groupingBy(Salary::getEmployeeId));
        return employees.findAllByOrderByNumber().stream()
                .map(e -> EmployeeView.of(e, byEmployee.getOrDefault(e.getId(), List.of())))
                .toList();
    }

    @Transactional(readOnly = true)
    public EmployeeView get(String number) {
        return view(find(number));
    }

    @Transactional
    public EmployeeView create(NewEmployee form, String by) {
        BigDecimal gross = gross(form.monthlyGross());
        checkFamily(form.familySituation(), form.children());
        refuseIfLocked(form.hireDate());
        String rib = form.rib() == null || form.rib().isBlank() ? null : Rib.parse(form.rib());
        if (employees.existsByNumber(form.number().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "EMPLOYEE_NUMBER_TAKEN");
        }
        Employee employee = new Employee(form.number().trim(), form.fullName(), form.hireDate());
        employee.setFamily(form.familySituation(), form.children());
        employee.setJobTitle(form.jobTitle());
        employee.setRib(rib);
        employees.save(employee);
        salaries.save(new Salary(employee.getId(), gross, form.hireDate()));
        return changed(employee, by, Instant.now(clock), null, null);
    }

    @Transactional
    public EmployeeView update(String number, EmployeeChanges form, String by) {
        Employee employee = find(number);
        checkFamily(form.familySituation(), form.children());
        if (!form.hireDate().equals(employee.getHireDate())) {
            refuseIfLocked(employee.getHireDate());
            refuseIfLocked(form.hireDate());
        }
        employee.rename(form.fullName());
        employee.hiredOn(form.hireDate());
        employee.setFamily(form.familySituation(), form.children());
        if (form.jobTitle() != null) {
            employee.setJobTitle(form.jobTitle());
        }
        return changed(employee, by, Instant.now(clock), null, null);
    }

    /** The RIB changes no pay, so the month's run is not sent back to draft. */
    @Transactional
    public EmployeeView setBankAccount(String number, String rib) {
        Employee employee = find(number);
        employee.setRib(Rib.parse(rib));
        return view(employee);
    }

    /**
     * A new gross from any day after hire, outside approved months. Without a day it starts on the
     * first day no approved run covers.
     */
    @Transactional
    public EmployeeView changeSalary(
            String number, String monthlyGross, LocalDate validFrom, String by) {
        return changeSalary(number, monthlyGross, validFrom, by, Instant.now(clock));
    }

    /** The demo story replays a past raise at its own time; the API always uses now. */
    @Transactional
    public EmployeeView changeSalary(String number, String monthlyGross, String by, Instant at) {
        return changeSalary(number, monthlyGross, null, by, at);
    }

    private EmployeeView changeSalary(
            String number, String monthlyGross, LocalDate validFrom, String by, Instant at) {
        Employee employee = find(number);
        BigDecimal gross = gross(monthlyGross);
        LocalDate from = startOf(employee, validFrom);
        String before =
                salaries.findByEmployeeIdOrderByValidFromDesc(employee.getId()).stream()
                        .filter(s -> !s.getValidFrom().isAfter(from))
                        .findFirst()
                        .map(s -> Money.of(s.getMonthlyGross()).toString())
                        .orElse(null);
        salaries.findByEmployeeIdAndValidFrom(employee.getId(), from)
                .ifPresentOrElse(
                        s -> s.changeGross(gross),
                        () -> salaries.save(new Salary(employee.getId(), gross, from)));
        return changed(employee, by, at, before, Money.of(gross).toString());
    }

    /** The last day paid; leaving inside an approved month, or before hire, is refused. */
    @Transactional
    public EmployeeView setEndDate(String number, LocalDate endDate, String by) {
        Employee employee = find(number);
        if (endDate != null && endDate.isBefore(employee.getHireDate())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "END_DATE_BEFORE_HIRE");
        }
        for (LocalDate day : new LocalDate[] {endDate, employee.getEndDate()}) {
            if (day != null && locked.isLocked(day)) {
                throw new ApiException(HttpStatus.CONFLICT, "END_DATE_IN_LOCKED_PERIOD");
            }
        }
        employee.leavesOn(endDate);
        return changed(employee, by, Instant.now(clock), null, null);
    }

    private LocalDate startOf(Employee employee, LocalDate validFrom) {
        if (validFrom == null) {
            return later(locked.firstOpenDay(), employee.getHireDate());
        }
        if (validFrom.isBefore(employee.getHireDate())) {
            throw new ApiException(HttpStatus.UNPROCESSABLE_ENTITY, "SALARY_BEFORE_HIRE");
        }
        if (locked.isLocked(validFrom)) {
            throw new ApiException(HttpStatus.CONFLICT, "SALARY_IN_LOCKED_PERIOD");
        }
        return validFrom;
    }

    private Employee find(String number) {
        return employees
                .findByNumber(number)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND"));
    }

    private EmployeeView changed(Employee employee, String by, Instant at, String from, String to) {
        events.publishEvent(
                new EmployeeChanged(employee.getNumber(), employee.fullName(), by, at, from, to));
        return view(employee);
    }

    private EmployeeView view(Employee employee) {
        return EmployeeView.of(
                employee, salaries.findByEmployeeIdOrderByValidFromDesc(employee.getId()));
    }

    private void refuseIfLocked(LocalDate day) {
        if (locked.isLocked(day)) {
            throw new ApiException(HttpStatus.CONFLICT, "PERIOD_LOCKED");
        }
    }

    private static BigDecimal gross(String text) {
        String value = text == null ? "" : text.trim();
        if (!GROSS.matcher(value).matches() || new BigDecimal(value).signum() <= 0) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "GROSS_INVALID");
        }
        return new BigDecimal(value);
    }

    private static void checkFamily(FamilySituation situation, Integer children) {
        if ((situation == null) != (children == null)) {
            throw new ApiException(HttpStatus.BAD_REQUEST, "VALIDATION_FAILED");
        }
    }

    private static LocalDate later(LocalDate a, LocalDate b) {
        return a.isAfter(b) ? a : b;
    }
}
