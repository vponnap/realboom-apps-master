package com.railcab.ims.integration.repository.jpa;

import java.util.List;
import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.integration.DeadLetterMessage;
import com.railcab.ims.integration.DeadLetterMessageRepository;
import com.railcab.ims.integration.persistence.jpa.DeadLetterMessageEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class DeadLetterMessageJpaRepositoryAdapter implements DeadLetterMessageRepository {

    private final DeadLetterMessageJpaSpringRepository springRepository;

    DeadLetterMessageJpaRepositoryAdapter(DeadLetterMessageJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public DeadLetterMessage save(DeadLetterMessage message) {
        return toDomain(springRepository.save(toEntity(message)));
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

    private DeadLetterMessage toDomain(DeadLetterMessageEntity entity) {
        return DeadLetterMessage.builder()
                .id(entity.getId())
                .sourceInterface(entity.getSourceInterface())
                .payload(entity.getPayload())
                .errorReason(entity.getErrorReason())
                .receivedAt(entity.getReceivedAt())
                .retryCount(entity.getRetryCount())
                .resolved(entity.isResolved())
                .build();
    }

    private DeadLetterMessageEntity toEntity(DeadLetterMessage message) {
        return DeadLetterMessageEntity.builder()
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
