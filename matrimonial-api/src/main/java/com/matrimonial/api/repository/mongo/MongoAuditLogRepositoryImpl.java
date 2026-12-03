package com.matrimonial.api.repository.mongo;

import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.repository.AuditLogRepository;
import com.matrimonial.api.repository.mapper.AuditLogMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
@Profile("mongo")
@RequiredArgsConstructor
public class MongoAuditLogRepositoryImpl implements AuditLogRepository {

    private final SpringDataAuditLogMongoRepository springDataAuditLogMongoRepository;
    private final AuditLogMapper auditLogMapper;

    @Override
    public AuditLog save(AuditLog auditLog) {
        var saved = springDataAuditLogMongoRepository.save(auditLogMapper.toDocument(auditLog));
        return auditLogMapper.toDomain(saved);
    }

    @Override
    public List<AuditLog> findRecent(int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), size > 0 ? size : 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        return springDataAuditLogMongoRepository.findAll(pageable).stream()
                .map(auditLogMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataAuditLogMongoRepository.count();
    }

    @Override
    public List<AuditLog> findCreatedBetween(Instant from, Instant to) {
        return springDataAuditLogMongoRepository.findCreatedBetween(from, to).stream()
                .map(auditLogMapper::toDomain)
                .toList();
    }
}
