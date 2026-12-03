package com.railcab.reports.setup.audit.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.persistence.jpa.AuditLogEntryEntity;
import com.railcab.reports.setup.audit.repository.AuditLogEntryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class AuditLogEntryJpaRepositoryAdapter implements AuditLogEntryRepository {

    private final AuditLogEntryJpaSpringRepository springRepository;

    public AuditLogEntryJpaRepositoryAdapter(AuditLogEntryJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public AuditLogEntry save(AuditLogEntry entry) {
        AuditLogEntryEntity entity = AuditLogEntryEntity.builder().id(entry.getId()).payload(entry).build();
        AuditLogEntryEntity saved = springRepository.save(entity);
        AuditLogEntry result = saved.getPayload();
        result.setId(saved.getId());
        return result;
    }

    @Override
    public Optional<AuditLogEntry> findById(String id) {
        return springRepository.findById(id).map(entity -> {
            AuditLogEntry entry = entity.getPayload();
            entry.setId(entity.getId());
            return entry;
        });
    }
}
