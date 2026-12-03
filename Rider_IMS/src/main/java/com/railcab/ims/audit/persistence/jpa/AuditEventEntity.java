package com.railcab.ims.audit.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.audit.AuditEvent}.
 * Mapped to/from the domain class by {@code AuditEventJpaRepositoryAdapter}.
 *
 * <p>FR-SEC-005: append-only — no update/delete method exists on the port or either adapter.
 */
@Entity
@Table(name = "audit_events",
        indexes = @Index(name = "idx_audit_events_subject", columnList = "subject_type, subject_id"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEventEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;

    @Column(name = "actor_id", nullable = false, length = 100)
    private String actorId;

    @Column(name = "subject_type", nullable = false, length = 100)
    private String subjectType;

    @Column(name = "subject_id", nullable = false, length = 36)
    private String subjectId;

    @Column(nullable = false, length = 50)
    private String action;

    @Column(name = "before_value", columnDefinition = "TEXT")
    private String beforeValue;

    @Column(name = "after_value", columnDefinition = "TEXT")
    private String afterValue;

    @Column(length = 1000)
    private String reason;

    @Column(name = "correlation_id", length = 100)
    private String correlationId;
}
