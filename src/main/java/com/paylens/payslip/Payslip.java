package com.paylens.payslip;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.math.BigDecimal;
import java.time.Instant;
import org.hibernate.annotations.Immutable;

/** Written once at calculation, never updated: a new calculation replaces it. */
@Entity
@Immutable
@Table(name = "payslip")
public class Payslip {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id")
    private Long runId;

    @Column(name = "employee_id")
    private Long employeeId;

    @Column(name = "rule_version_id")
    private Long ruleVersionId;

    private BigDecimal gross;

    private BigDecimal net;

    @Column(name = "employer_cost")
    private BigDecimal employerCost;

    @Column(name = "calculated_at")
    private Instant calculatedAt;

    protected Payslip() {}

    public Payslip(
            Long runId,
            Long employeeId,
            Long ruleVersionId,
            BigDecimal gross,
            BigDecimal net,
            BigDecimal employerCost,
            Instant calculatedAt) {
        this.runId = runId;
        this.employeeId = employeeId;
        this.ruleVersionId = ruleVersionId;
        this.gross = gross;
        this.net = net;
        this.employerCost = employerCost;
        this.calculatedAt = calculatedAt;
    }

    public Long getId() {
        return id;
    }
}
