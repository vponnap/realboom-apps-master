package com.railcab.ims.audit.repository.jpa;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.audit.AuditEvent;
import com.railcab.ims.audit.AuditEventRepository;
import com.railcab.ims.audit.persistence.jpa.AuditEventEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class AuditEventJpaRepositoryAdapter implements AuditEventRepository {

    private final AuditEventJpaSpringRepository springRepository;

    AuditEventJpaRepositoryAdapter(AuditEventJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public AuditEvent append(AuditEvent event) {
        return toDomain(springRepository.save(toEntity(event)));
    }

    @Override
    public List<AuditEvent> findBySubject(String subjectType, String subjectId) {
        return springRepository.findBySubjectTypeAndSubjectIdOrderByOccurredAtDesc(subjectType, subjectId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    private AuditEvent toDomain(AuditEventEntity entity) {
        return AuditEvent.builder()
                .id(entity.getId())
                .occurredAt(entity.getOccurredAt())
                .actorId(entity.getActorId())
                .subjectType(entity.getSubjectType())
                .subjectId(entity.getSubjectId())
                .action(entity.getAction())
                .beforeValue(entity.getBeforeValue())
                .afterValue(entity.getAfterValue())
                .reason(entity.getReason())
                .correlationId(entity.getCorrelationId())
                .build();
    }

    private AuditEventEntity toEntity(AuditEvent event) {
        return AuditEventEntity.builder()
                .id(event.getId())
                .occurredAt(event.getOccurredAt())
                .actorId(event.getActorId())
                .subjectType(event.getSubjectType())
                .subjectId(event.getSubjectId())
                .action(event.getAction())
                .beforeValue(event.getBeforeValue())
                .afterValue(event.getAfterValue())
                .reason(event.getReason())
                .correlationId(event.getCorrelationId())
                .build();
    }
}
