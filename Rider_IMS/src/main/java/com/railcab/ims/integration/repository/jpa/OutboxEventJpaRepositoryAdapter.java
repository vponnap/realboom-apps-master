package com.railcab.ims.integration.repository.jpa;

import java.time.Instant;
import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Repository;

import com.railcab.ims.integration.OutboxEvent;
import com.railcab.ims.integration.OutboxEventRepository;
import com.railcab.ims.integration.persistence.jpa.OutboxEventEntity;

@Repository
@ConditionalOnProperty(prefix = "railcab.ims.persistence", name = "type", havingValue = "mysql", matchIfMissing = true)
class OutboxEventJpaRepositoryAdapter implements OutboxEventRepository {

    private final OutboxEventJpaSpringRepository springRepository;

    OutboxEventJpaRepositoryAdapter(OutboxEventJpaSpringRepository springRepository) {
        this.springRepository = springRepository;
    }

    @Override
    public OutboxEvent append(OutboxEvent event) {
        return toDomain(springRepository.save(toEntity(event)));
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
        return springRepository.findAllOrderByOccurredAtAsc(PageRequest.of(0, limit))
                .stream()
                .map(this::toDomain)
                .toList();
    }

    private OutboxEvent toDomain(OutboxEventEntity entity) {
        return OutboxEvent.builder()
                .id(entity.getId())
                .eventType(entity.getEventType())
                .aggregateKey(entity.getAggregateKey())
                .payloadJson(entity.getPayloadJson())
                .occurredAt(entity.getOccurredAt())
                .build();
    }

    private OutboxEventEntity toEntity(OutboxEvent event) {
        return OutboxEventEntity.builder()
                .id(event.getId())
                .eventType(event.getEventType())
                .aggregateKey(event.getAggregateKey())
                .payloadJson(event.getPayloadJson())
                .occurredAt(event.getOccurredAt())
                .build();
    }
}
