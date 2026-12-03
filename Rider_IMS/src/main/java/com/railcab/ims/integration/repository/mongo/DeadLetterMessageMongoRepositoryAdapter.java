package com.railcab.ims.integration.repository.mongo;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.integration.DeadLetterMessage;
import com.railcab.ims.integration.DeadLetterMessageRepository;
import com.railcab.ims.integration.persistence.mongo.DeadLetterMessageDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class DeadLetterMessageMongoRepositoryAdapter implements DeadLetterMessageRepository {

    private final DeadLetterMessageMongoSpringRepository springRepository;

    DeadLetterMessageMongoRepositoryAdapter(DeadLetterMessageMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public DeadLetterMessage save(DeadLetterMessage message) {
        return toDomain(springRepository.save(toDocument(message)));
    }

    @Override
    public Optional<DeadLetterMessage> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public List<DeadLetterMessage> findByResolvedFalse() {
        return springRepository.findByResolvedFalse().stream().map(this::toDomain).toList();
    }

    @Override
    public long countByResolvedFalse() {
        return springRepository.countByResolvedFalse();
    }

    private DeadLetterMessage toDomain(DeadLetterMessageDocument doc) {
        return DeadLetterMessage.builder()
                .id(doc.getId())
                .sourceInterface(doc.getSourceInterface())
                .payload(doc.getPayload())
                .errorReason(doc.getErrorReason())
                .receivedAt(doc.getReceivedAt())
                .retryCount(doc.getRetryCount())
                .resolved(doc.isResolved())
                .build();
    }

    private DeadLetterMessageDocument toDocument(DeadLetterMessage message) {
        return DeadLetterMessageDocument.builder()
                .id(message.getId())
                .sourceInterface(message.getSourceInterface())
                .payload(message.getPayload())
                .errorReason(message.getErrorReason())
                .receivedAt(message.getReceivedAt())
                .retryCount(message.getRetryCount())
                .resolved(message.isResolved())
                .build();
    }
}
