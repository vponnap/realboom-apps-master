package com.rider.admin.audit.outbox;

import java.time.Instant;
import java.util.Collection;
import java.util.List;

/**
 * Persistence port of the audit outbox. {@link DocumentAuditOutboxRepository} backs it with the service's
 * DocumentStore, so it follows {@code rider.admin.persistence.type} (Mongo or Postgres) like the other repositories.
 */
public interface AuditOutboxRepository {

    /** Inserts the entry (same id replaces, so re-enqueueing an event is harmless). */
    void save(AuditOutboxEntry entry);

    long count();

    /** Oldest-first entries whose next attempt time has come. */
    List<AuditOutboxEntry> findDue(Instant now, int limit);

    void deleteByIds(Collection<String> ids);

    /** Removes entries created before {@code cutoff}; returns how many. */
    long deleteCreatedBefore(Instant cutoff);

    /** Atomically takes the drain lease if it is free or expired. */
    boolean tryAcquireLease(String owner, Instant now, Instant until);

    void releaseLease(String owner);
}
