package com.paylens.employee;

import com.paylens.employee.EmployeeForms.BankAccount;
import com.paylens.employee.EmployeeForms.EmployeeChanges;
import com.paylens.employee.EmployeeForms.EndDate;
import com.paylens.employee.EmployeeForms.NewEmployee;
import com.paylens.employee.EmployeeForms.NewSalary;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

/** Employees are addressed by their employee number, the key HR already uses. */
@RestController
@RequestMapping("/api/employees")
class EmployeeController {

    private final EmployeeService service;

    EmployeeController(EmployeeService service) {
        this.service = service;
    }

    @GetMapping
    List<EmployeeView> list() {
        return service.list();
    }

    @PostMapping
    @ResponseStatus(HttpStatus.CREATED)
    EmployeeView create(@Valid @RequestBody NewEmployee form, @AuthenticationPrincipal Jwt jwt) {
        return service.create(form, jwt.getSubject());
    }

    @GetMapping("/{number}")
    EmployeeView get(@PathVariable String number) {
        return service.get(number);
    }

    @PutMapping("/{number}")
    EmployeeView update(
            @PathVariable String number,
            @Valid @RequestBody EmployeeChanges form,
            @AuthenticationPrincipal Jwt jwt) {
        return service.update(number, form, jwt.getSubject());
    }

    @PostMapping("/{number}/salaries")
    EmployeeView changeSalary(
            @PathVariable String number,
            @Valid @RequestBody NewSalary form,
            @AuthenticationPrincipal Jwt jwt) {
        return service.changeSalary(
                number, form.monthlyGross(), form.validFrom(), jwt.getSubject());
    }

    @PutMapping("/{number}/end-date")
    EmployeeView setEndDate(
            @PathVariable String number,
            @RequestBody EndDate form,
            @AuthenticationPrincipal Jwt jwt) {
        return service.setEndDate(number, form.endDate(), jwt.getSubject());
    }

    @PutMapping("/{number}/bank-account")
    EmployeeView setBankAccount(@PathVariable String number, @RequestBody BankAccount form) {
        return service.setBankAccount(number, form.rib());
    }
}
