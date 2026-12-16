package com.paylens.employee;

import java.time.Instant;

/**
 * Published when HR changes an employee, so results calculated before can be dropped. from and to
 * are the monthly gross before and after a salary change; both are null for other changes.
 */
public record EmployeeChanged(
        String number, String fullName, String by, Instant at, String from, String to) {}
