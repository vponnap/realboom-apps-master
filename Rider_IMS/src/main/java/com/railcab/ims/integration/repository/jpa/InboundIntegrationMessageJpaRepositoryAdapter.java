package com.railcab.ims.integration.repository.jpa;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;
import com.railcab.ims.integration.InboundIntegrationMessage;
import com.railcab.ims.integration.InboundIntegrationMessageRepository;
import com.railcab.ims.integration.persistence.jpa.InboundIntegrationMessageEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class InboundIntegrationMessageJpaRepositoryAdapter implements InboundIntegrationMessageRepository {

    private final InboundIntegrationMessageJpaSpringRepository springRepository;

    InboundIntegrationMessageJpaRepositoryAdapter(InboundIntegrationMessageJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public InboundIntegrationMessage save(InboundIntegrationMessage message) {
        return toDomain(springRepository.save(toEntity(message)));
    }

    @Override
    public Optional<InboundIntegrationMessage> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public long countByStatus(IntegrationMessageStatus status) {
        return springRepository.countByStatus(status);
    }

    private InboundIntegrationMessage toDomain(InboundIntegrationMessageEntity entity) {
        return InboundIntegrationMessage.builder()
                .id(entity.getId())
                .channel(entity.getChannel())
                .transactionSetOrFileName(entity.getTransactionSetOrFileName())
                .partnerId(entity.getPartnerId())
                .rawPayload(entity.getRawPayload())
                .status(entity.getStatus())
                .errorReason(entity.getErrorReason())
                .receivedAt(entity.getReceivedAt())
                .processedAt(entity.getProcessedAt())
                .build();
    }

    private InboundIntegrationMessageEntity toEntity(InboundIntegrationMessage message) {
        return InboundIntegrationMessageEntity.builder()
                .id(message.getId())
                .channel(message.getChannel())
                .transactionSetOrFileName(message.getTransactionSetOrFileName())
                .partnerId(message.getPartnerId())
                .rawPayload(message.getRawPayload())
                .status(message.getStatus())
                .errorReason(message.getErrorReason())
                .receivedAt(message.getReceivedAt())
                .processedAt(message.getProcessedAt())
                .build();
    }
}
