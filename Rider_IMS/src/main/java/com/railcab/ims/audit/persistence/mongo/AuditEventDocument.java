package com.railcab.ims.audit.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.CompoundIndex;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.audit.AuditEvent}.
 * Mapped to/from the domain class by {@code AuditEventMongoRepositoryAdapter}.
 *
 * <p>FR-SEC-005: append-only — no update/delete method exists on the port or either adapter.
 */
@Document(collection = "audit_events")
@CompoundIndex(name = "idx_audit_events_subject", def = "{'subjectType': 1, 'subjectId': 1}")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditEventDocument {

    @Id
    private String id;

    private Instant occurredAt;
    private String actorId;
    private String subjectType;
    private String subjectId;
    private String action;
    private String beforeValue;
    private String afterValue;
    private String reason;
    private String correlationId;
}
