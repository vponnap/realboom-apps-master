package com.rider.admin.audit.outbox;

import com.rider.admin.shared.persistence.DocumentTable;
import lombok.Data;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import java.time.Instant;

/**
 * One audit event waiting to be delivered to Rider_AuditService. The id is the event's own {@code eventId}, so
 * enqueueing the same event twice cannot create two rows and the ingest (idempotent on eventId) never double-counts.
 * The redacted event is kept as a JSON string (event details may contain keys Mongo cannot store as field names).
 */
@Data
@Document(collection = AuditOutboxConstants.ENTRY_COLLECTION)
@DocumentTable(AuditOutboxConstants.ENTRY_COLLECTION)
public class AuditOutboxEntry {

    @Id
    private String id;

    /** Organization the event belongs to (from the request context), carried for diagnostics and per-tenant triage. */
    private String tenantId;

    private String payloadJson;
    private int attempts;
    private String lastError;

    @Indexed
    private Instant createdAt;

    @Indexed
    private Instant nextAttemptAt;
}
