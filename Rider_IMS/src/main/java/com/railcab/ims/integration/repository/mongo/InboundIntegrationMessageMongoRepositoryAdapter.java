package com.railcab.ims.integration.repository.mongo;

import java.util.Optional;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Repository;

import com.railcab.ims.enums.ImsEnums.IntegrationMessageStatus;
import com.railcab.ims.integration.InboundIntegrationMessage;
import com.railcab.ims.integration.InboundIntegrationMessageRepository;
import com.railcab.ims.integration.persistence.mongo.InboundIntegrationMessageDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class InboundIntegrationMessageMongoRepositoryAdapter implements InboundIntegrationMessageRepository {

    private final InboundIntegrationMessageMongoSpringRepository springRepository;

    InboundIntegrationMessageMongoRepositoryAdapter(InboundIntegrationMessageMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public InboundIntegrationMessage save(InboundIntegrationMessage message) {
        return toDomain(springRepository.save(toDocument(message)));
    }

    @Override
    public Optional<InboundIntegrationMessage> findById(String id) {
        return springRepository.findById(id).map(this::toDomain);
    }

    @Override
    public long countByStatus(IntegrationMessageStatus status) {
        return springRepository.countByStatus(status);
    }

    private InboundIntegrationMessage toDomain(InboundIntegrationMessageDocument doc) {
        return InboundIntegrationMessage.builder()
                .id(doc.getId())
                .channel(doc.getChannel())
                .transactionSetOrFileName(doc.getTransactionSetOrFileName())
                .partnerId(doc.getPartnerId())
                .rawPayload(doc.getRawPayload())
                .status(doc.getStatus())
                .errorReason(doc.getErrorReason())
                .receivedAt(doc.getReceivedAt())
                .processedAt(doc.getProcessedAt())
                .build();
    }

    private InboundIntegrationMessageDocument toDocument(InboundIntegrationMessage message) {
        return InboundIntegrationMessageDocument.builder()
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
