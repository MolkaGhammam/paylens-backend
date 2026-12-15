package com.paylens.payroll.run;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;

@Entity
@Table(name = "payroll_run")
public class PayrollRun {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    private String period;

    @Enumerated(EnumType.STRING)
    private RunStatus status;

    @Column(name = "opened_by")
    private Long openedBy;

    @Column(name = "opened_at")
    private Instant openedAt;

    @Column(name = "approved_by")
    private Long approvedBy;

    @Column(name = "approved_at")
    private Instant approvedAt;

    protected PayrollRun() {}

    PayrollRun(String period, Long openedBy, Instant openedAt) {
        this.period = period;
        this.status = RunStatus.DRAFT;
        this.openedBy = openedBy;
        this.openedAt = openedAt;
    }

    void calculated() {
        status = RunStatus.CALCULATED;
    }

    void approve(Long userId, Instant at) {
        status = RunStatus.APPROVED;
        approvedBy = userId;
        approvedAt = at;
    }

    void backToDraft() {
        status = RunStatus.DRAFT;
    }

    public Long getId() {
        return id;
    }

    public String getPeriod() {
        return period;
    }

    public RunStatus getStatus() {
        return status;
    }

    public Long getApprovedBy() {
        return approvedBy;
    }

    public Instant getApprovedAt() {
        return approvedAt;
    }
}
