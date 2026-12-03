package com.railcab.reports.setup.audit.repository.jpa;

import org.springframework.data.jpa.repository.JpaRepository;

import com.railcab.reports.setup.audit.persistence.jpa.AuditLogEntryEntity;

public interface AuditLogEntryJpaSpringRepository extends JpaRepository<AuditLogEntryEntity, String> {
}
