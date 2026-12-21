package com.paylens.employee;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;

/** Request bodies. The gross is a string so that no float ever touches money. */
public final class EmployeeForms {

    private EmployeeForms() {}

    record NewEmployee(
            @NotBlank @Size(max = 200) String fullName,
            @NotBlank @Size(max = 10) String number,
            @NotNull LocalDate hireDate,
            FamilySituation familySituation,
            @Min(0) @Max(20) Integer children,
            @NotNull String monthlyGross,
            @Size(max = 80) String jobTitle,
            String rib) {}

    /** A null jobTitle keeps the current one; a blank one clears it. */
    public record EmployeeChanges(
            @NotBlank @Size(max = 200) String fullName,
            @NotNull LocalDate hireDate,
            FamilySituation familySituation,
            @Min(0) @Max(20) Integer children,
            @Size(max = 80) String jobTitle) {}

    /** validFrom may be any day; without it the salary starts on the first open day. */
    record NewSalary(@NotNull String monthlyGross, LocalDate validFrom) {}

    /** Spaces are allowed: banks print a RIB in groups. */
    record BankAccount(String rib) {}

    /** A null endDate means the employee is not leaving. */
    record EndDate(LocalDate endDate) {}
}
