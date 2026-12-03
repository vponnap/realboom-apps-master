package com.matrimonial.api.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;import java.time.Instant;

import java.util.List;

interface SpringDataAuditLogJpaRepository extends JpaRepository<AuditLogEntity, String> {
    // findAll(Pageable) and count() are inherited - no custom query needed.

    List<AuditLogEntity> findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(Instant from, Instant to);
}
