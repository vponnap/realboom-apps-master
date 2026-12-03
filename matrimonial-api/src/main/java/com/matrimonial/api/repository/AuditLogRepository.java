package com.matrimonial.api.repository;

import com.matrimonial.api.domain.AuditLog;

import java.time.Instant;
import java.util.List;

public interface AuditLogRepository {
    AuditLog save(AuditLog auditLog);

    /** Most-recent-first, paginated. */
    List<AuditLog> findRecent(int page, int size);

    long count();

    /** Analytics: rows created in [from, to) - half-open so adjacent time buckets never double-count. */
    List<AuditLog> findCreatedBetween(Instant from, Instant to);
}
