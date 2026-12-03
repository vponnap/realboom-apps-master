package com.railcab.reports.setup.audit.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.mongodb.core.query.Criteria;
import org.springframework.stereotype.Repository;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.mongo.ReportsMongoTemplate;
import com.railcab.reports.setup.audit.model.AuditLogEntry;
import com.railcab.reports.setup.audit.repository.AuditLogEntryRepository;

@Repository
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "mongo", matchIfMissing = true)
public class AuditLogEntryMongoRepositoryAdapter implements AuditLogEntryRepository {

    private final ReportsMongoTemplate<AuditLogEntry> mongoTemplate;

    public AuditLogEntryMongoRepositoryAdapter(ReportsMongoTemplate<AuditLogEntry> mongoTemplate) {
        this.mongoTemplate = mongoTemplate;
    }

    @Override
    public AuditLogEntry save(AuditLogEntry entry) {
        return mongoTemplate.createRecord(entry);
    }

    @Override
    public Optional<AuditLogEntry> findById(String id) {
        Criteria criteria = Criteria.where(ReportsConstants.ID).is(id);
        return Optional.ofNullable(mongoTemplate.findOneWithCriteria(AuditLogEntry.class, criteria));
    }
}
