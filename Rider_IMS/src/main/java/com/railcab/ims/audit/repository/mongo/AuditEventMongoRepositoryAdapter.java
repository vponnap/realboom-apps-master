package com.railcab.ims.audit.repository.mongo;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.audit.AuditEvent;
import com.railcab.ims.audit.AuditEventRepository;
import com.railcab.ims.audit.persistence.mongo.AuditEventDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class AuditEventMongoRepositoryAdapter implements AuditEventRepository {

    private final AuditEventMongoSpringRepository springRepository;

    AuditEventMongoRepositoryAdapter(AuditEventMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public AuditEvent append(AuditEvent event) {
        return toDomain(springRepository.save(toDocument(event)));
    }

    @Override
    public List<AuditEvent> findBySubject(String subjectType, String subjectId) {
        return springRepository.findBySubjectTypeAndSubjectIdOrderByOccurredAtDesc(subjectType, subjectId)
                .stream()
                .map(this::toDomain)
                .toList();
    }

    private AuditEvent toDomain(AuditEventDocument doc) {
        return AuditEvent.builder()
                .id(doc.getId())
                .occurredAt(doc.getOccurredAt())
                .actorId(doc.getActorId())
                .subjectType(doc.getSubjectType())
                .subjectId(doc.getSubjectId())
                .action(doc.getAction())
                .beforeValue(doc.getBeforeValue())
                .afterValue(doc.getAfterValue())
                .reason(doc.getReason())
                .correlationId(doc.getCorrelationId())
                .build();
    }

    private AuditEventDocument toDocument(AuditEvent event) {
        return AuditEventDocument.builder()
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
