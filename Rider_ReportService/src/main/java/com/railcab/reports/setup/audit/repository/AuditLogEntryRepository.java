package com.railcab.reports.setup.audit.repository;

import java.util.Optional;

import com.railcab.reports.setup.audit.model.AuditLogEntry;

public interface AuditLogEntryRepository {

    AuditLogEntry save(AuditLogEntry entry);

    Optional<AuditLogEntry> findById(String id);
}
