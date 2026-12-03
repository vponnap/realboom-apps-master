package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.AuditLog;
import com.matrimonial.api.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Profile;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
@Profile({"mysql", "postgresql"})
@RequiredArgsConstructor
public class JpaAuditLogRepositoryImpl implements AuditLogRepository {

    private final SpringDataAuditLogJpaRepository springDataAuditLogJpaRepository;
    private final AuditLogEntityMapper auditLogEntityMapper;

    @Override
    public AuditLog save(AuditLog auditLog) {
        var saved = springDataAuditLogJpaRepository.save(auditLogEntityMapper.toEntity(auditLog));
        return auditLogEntityMapper.toDomain(saved);
    }

    @Override
    public List<AuditLog> findRecent(int page, int size) {
        var pageable = PageRequest.of(Math.max(page, 0), size > 0 ? size : 20, Sort.by(Sort.Direction.DESC, "createdAt"));
        return springDataAuditLogJpaRepository.findAll(pageable).stream()
                .map(auditLogEntityMapper::toDomain)
                .toList();
    }

    @Override
    public long count() {
        return springDataAuditLogJpaRepository.count();
    }

    @Override
    public List<AuditLog> findCreatedBetween(Instant from, Instant to) {
        return springDataAuditLogJpaRepository.findByCreatedAtGreaterThanEqualAndCreatedAtLessThan(from, to).stream()
                .map(auditLogEntityMapper::toDomain)
                .toList();
    }
}
