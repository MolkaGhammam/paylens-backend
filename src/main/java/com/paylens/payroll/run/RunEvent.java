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
import java.util.Map;
import org.hibernate.annotations.Immutable;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.type.SqlTypes;

/** One line of a run's history. Never changed once written. */
@Entity
@Immutable
@Table(name = "run_event")
class RunEvent {

    enum Type {
        OPENED,
        CALCULATED,
        BACK_TO_DRAFT,
        INPUTS_CHANGED,
        APPROVED,
        PAYMENT_FILE_CREATED,
        PAID,
        CORRECTION_OPENED,
        CORRECTION_INPUTS_CHANGED
    }

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "run_id")
    private Long runId;

    @Enumerated(EnumType.STRING)
    private Type type;

    @Column(name = "user_id")
    private Long userId;

    private Instant at;

    @JdbcTypeCode(SqlTypes.JSON)
    private Map<String, Object> detail;

    protected RunEvent() {}

    RunEvent(Long runId, Type type, Long userId, Instant at, Map<String, Object> detail) {
        this.runId = runId;
        this.type = type;
        this.userId = userId;
        this.at = at;
        this.detail = detail;
    }

    Long getRunId() {
        return runId;
    }

    Type getType() {
        return type;
    }

    Long getUserId() {
        return userId;
    }

    Instant getAt() {
        return at;
    }

    Map<String, Object> getDetail() {
        return detail;
    }
}
