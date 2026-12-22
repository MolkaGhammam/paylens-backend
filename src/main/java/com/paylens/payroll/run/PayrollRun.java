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
import java.time.LocalDate;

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

    @Enumerated(EnumType.STRING)
    private RunKind kind;

    @Column(name = "correction_no")
    private Integer correctionNo;

    @Column(name = "corrects_run_id")
    private Long correctsRunId;

    /** Why a correction was opened; payroll and HR only. */
    private String reason;

    @Column(name = "paid_on")
    private LocalDate paidOn;

    @Column(name = "paid_by")
    private Long paidBy;

    @Column(name = "paid_at")
    private Instant paidAt;

    protected PayrollRun() {}

    PayrollRun(String period, Long openedBy, Instant openedAt) {
        this.period = period;
        this.status = RunStatus.DRAFT;
        this.openedBy = openedBy;
        this.openedAt = openedAt;
        this.kind = RunKind.REGULAR;
    }

    private PayrollRun(
            String period, int number, Long corrects, String reason, Long openedBy, Instant at) {
        this(period, openedBy, at);
        this.kind = RunKind.CORRECTION;
        this.correctionNo = number;
        this.correctsRunId = corrects;
        this.reason = reason;
    }

    /** Correction number n of a month, linked to the regular run it corrects. */
    public static PayrollRun correction(
            PayrollRun corrects, int number, String reason, Long openedBy, Instant at) {
        return new PayrollRun(corrects.getPeriod(), number, corrects.getId(), reason, openedBy, at);
    }

    public void calculated() {
        status = RunStatus.CALCULATED;
    }

    public void approve(Long userId, Instant at) {
        status = RunStatus.APPROVED;
        approvedBy = userId;
        approvedAt = at;
    }

    /** Paid is final: nothing about the run changes after this. */
    public void pay(Long userId, LocalDate on, Instant at) {
        status = RunStatus.PAID;
        paidBy = userId;
        paidOn = on;
        paidAt = at;
    }

    public void backToDraft() {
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

    /** Approved or paid: the run's payslips are final. */
    public boolean isApproved() {
        return status == RunStatus.APPROVED || status == RunStatus.PAID;
    }

    public RunKind getKind() {
        return kind;
    }

    public Integer getCorrectionNo() {
        return correctionNo;
    }

    public Long getCorrectsRunId() {
        return correctsRunId;
    }

    public String getReason() {
        return reason;
    }

    public LocalDate getPaidOn() {
        return paidOn;
    }

    public Long getPaidBy() {
        return paidBy;
    }

    public Instant getPaidAt() {
        return paidAt;
    }
}
