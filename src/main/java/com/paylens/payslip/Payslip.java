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

    /** 0 for the regular run, n for correction n. */
    private int version;

    @Column(name = "replaces_payslip_id")
    private Long replacesPayslipId;

    /** The family situation the IRPP was calculated with: SINGLE or HEAD_OF_HOUSEHOLD. */
    @Column(name = "marital_status")
    private String maritalStatus;

    private Integer children;

    protected Payslip() {}

    public Payslip(
            Long runId,
            Long employeeId,
            Long ruleVersionId,
            BigDecimal gross,
            BigDecimal net,
            BigDecimal employerCost,
            Instant calculatedAt,
            Family family) {
        this.runId = runId;
        this.employeeId = employeeId;
        this.ruleVersionId = ruleVersionId;
        this.gross = gross;
        this.net = net;
        this.employerCost = employerCost;
        this.calculatedAt = calculatedAt;
        this.maritalStatus = family.situation();
        this.children = family.children();
    }

    /** A correction's payslip: version n of the month, replacing the previous version. */
    public Payslip asVersion(int version, Long replacesPayslipId) {
        this.version = version;
        this.replacesPayslipId = replacesPayslipId;
        return this;
    }

    /** The family situation a payslip is calculated with. */
    public record Family(String situation, int children) {}

    public Long getId() {
        return id;
    }

    public int getVersion() {
        return version;
    }

    public Long getReplacesPayslipId() {
        return replacesPayslipId;
    }

    public Family family() {
        return maritalStatus == null ? null : new Family(maritalStatus, children);
    }
}
