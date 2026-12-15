package com.paylens.employee;

import com.paylens.api.ApiException;
import com.paylens.employee.EmployeeForms.EmployeeChanges;
import com.paylens.employee.EmployeeForms.NewEmployee;
import com.paylens.period.LockedPeriods;
import java.math.BigDecimal;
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

    EmployeeService(
            EmployeeRepository employees,
            SalaryRepository salaries,
            LockedPeriods locked,
            ApplicationEventPublisher events) {
        this.employees = employees;
        this.salaries = salaries;
        this.locked = locked;
        this.events = events;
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
    public EmployeeView create(NewEmployee form) {
        BigDecimal gross = gross(form.monthlyGross());
        checkFamily(form.familySituation(), form.children());
        refuseIfLocked(form.hireDate());
        if (employees.existsByNumber(form.number().trim())) {
            throw new ApiException(HttpStatus.CONFLICT, "EMPLOYEE_NUMBER_TAKEN");
        }
        Employee employee = new Employee(form.number().trim(), form.fullName(), form.hireDate());
        employee.setFamily(form.familySituation(), form.children());
        employees.save(employee);
        salaries.save(new Salary(employee.getId(), gross, form.hireDate()));
        return changed(employee);
    }

    @Transactional
    public EmployeeView update(String number, EmployeeChanges form) {
        Employee employee = find(number);
        checkFamily(form.familySituation(), form.children());
        if (!form.hireDate().equals(employee.getHireDate())) {
            refuseIfLocked(employee.getHireDate());
            refuseIfLocked(form.hireDate());
        }
        employee.rename(form.fullName());
        employee.hiredOn(form.hireDate());
        employee.setFamily(form.familySituation(), form.children());
        return changed(employee);
    }

    /** A new gross takes effect on the first day no approved run covers, never before hire. */
    @Transactional
    public EmployeeView changeSalary(String number, String monthlyGross) {
        Employee employee = find(number);
        BigDecimal gross = gross(monthlyGross);
        LocalDate from = later(locked.firstOpenDay(), employee.getHireDate());
        salaries.findByEmployeeIdAndValidFrom(employee.getId(), from)
                .ifPresentOrElse(
                        s -> s.changeGross(gross),
                        () -> salaries.save(new Salary(employee.getId(), gross, from)));
        return changed(employee);
    }

    private Employee find(String number) {
        return employees
                .findByNumber(number)
                .orElseThrow(() -> new ApiException(HttpStatus.NOT_FOUND, "EMPLOYEE_NOT_FOUND"));
    }

    private EmployeeView changed(Employee employee) {
        events.publishEvent(new EmployeeChanged(employee.getNumber()));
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
