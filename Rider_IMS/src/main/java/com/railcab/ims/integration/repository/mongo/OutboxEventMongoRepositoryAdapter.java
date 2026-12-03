package com.railcab.ims.integration.repository.mongo;

import java.time.Instant;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.railcab.ims.integration.OutboxEvent;
import com.railcab.ims.integration.OutboxEventRepository;
import com.railcab.ims.integration.persistence.mongo.OutboxEventDocument;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mongo")
class OutboxEventMongoRepositoryAdapter implements OutboxEventRepository {

    private final OutboxEventMongoSpringRepository springRepository;

    OutboxEventMongoRepositoryAdapter(OutboxEventMongoSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public OutboxEvent append(OutboxEvent event) {
        return toDomain(springRepository.save(toDocument(event)));
    }

    @Override
    public Page<OutboxEvent> findByOccurredAtAfterOrderByOccurredAtAsc(Instant since, Pageable pageable) {
        return springRepository.findByOccurredAtAfterOrderByOccurredAtAsc(since, pageable).map(this::toDomain);
    }

    @Override
    public long countByOccurredAtAfter(Instant since) {
        return springRepository.countByOccurredAtAfter(since);
    }

    @Override
    public List<OutboxEvent> findOldest(int limit) {
        return springRepository.findAllByOrderByOccurredAtAsc(PageRequest.of(0, limit))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    private OutboxEvent toDomain(OutboxEventDocument doc) {
        return OutboxEvent.builder()
                .id(doc.getId())
                .eventType(doc.getEventType())
                .aggregateKey(doc.getAggregateKey())
                .payloadJson(doc.getPayloadJson())
                .occurredAt(doc.getOccurredAt())
                .build();
    }

    private OutboxEventDocument toDocument(OutboxEvent event) {
        return OutboxEventDocument.builder()
                .id(event.getId())
                .eventType(event.getEventType())
                .aggregateKey(event.getAggregateKey())
                .payloadJson(event.getPayloadJson())
                .occurredAt(event.getOccurredAt())
                .build();
    }
}
