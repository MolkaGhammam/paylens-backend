package com.paylens.employee;

/** Published when HR changes an employee, so results calculated before can be dropped. */
public record EmployeeChanged(String number) {}
