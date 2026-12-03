package com.rider.admin.audit.outbox;

import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/** DocumentStore-backed (Mongo or Postgres, per rider.admin.persistence.type) adapter for {@link AuditOutboxRepository}. */
@Repository
public class DocumentAuditOutboxRepository implements AuditOutboxRepository {

    private final DocumentStore store;

    public DocumentAuditOutboxRepository(DocumentStore store) {
        this.store = store;
    }

    @Override
    public void save(AuditOutboxEntry entry) {
        store.save(entry);
    }

    @Override
    public long count() {
        return store.count(AuditOutboxEntry.class, DocQuery.all());
    }

    @Override
    public List<AuditOutboxEntry> findDue(Instant now, int limit) {
        return store.find(AuditOutboxEntry.class, DocQuery.all().lte("nextAttemptAt", now),
                Sort.by(Sort.Direction.ASC, "createdAt"), limit, 0);
    }

    @Override
    public void deleteByIds(Collection<String> ids) {
        if (ids.isEmpty()) return;
        store.delete(AuditOutboxEntry.class, DocQuery.all().in("id", ids));
    }

    @Override
    public long deleteCreatedBefore(Instant cutoff) {
        return store.delete(AuditOutboxEntry.class, DocQuery.all().lt("createdAt", cutoff));
    }

    @Override
    public boolean tryAcquireLease(String owner, Instant now, Instant until) {
        if (store.findById(AuditOutboxLease.class, AuditOutboxConstants.LEASE_ID).isEmpty()) {
            AuditOutboxLease lease = new AuditOutboxLease();
            lease.setId(AuditOutboxConstants.LEASE_ID);
            lease.setOwner("");
            lease.setLeaseUntil(Instant.EPOCH);
            store.save(lease);
        }
        // one conditional update: only an instance that sees the lease expired can flip it
        return store.update(AuditOutboxLease.class,
                DocQuery.where("id", AuditOutboxConstants.LEASE_ID).lt("leaseUntil", now),
                Map.of("owner", owner, "leaseUntil", until)) > 0;
    }

    @Override
    public void releaseLease(String owner) {
        store.update(AuditOutboxLease.class,
                DocQuery.where("id", AuditOutboxConstants.LEASE_ID).eq("owner", owner),
                Map.of("leaseUntil", Instant.EPOCH));
    }
}
