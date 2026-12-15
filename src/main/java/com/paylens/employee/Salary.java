package com.paylens.employee;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "salary")
public class Salary {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "employee_id")
    private Long employeeId;

    @Column(name = "monthly_gross")
    private BigDecimal monthlyGross;

    @Column(name = "valid_from")
    private LocalDate validFrom;

    protected Salary() {}

    Salary(Long employeeId, BigDecimal monthlyGross, LocalDate validFrom) {
        this.employeeId = employeeId;
        this.monthlyGross = monthlyGross;
        this.validFrom = validFrom;
    }

    void changeGross(BigDecimal monthlyGross) {
        this.monthlyGross = monthlyGross;
    }

    public Long getEmployeeId() {
        return employeeId;
    }

    public BigDecimal getMonthlyGross() {
        return monthlyGross;
    }

    public LocalDate getValidFrom() {
        return validFrom;
    }
}
