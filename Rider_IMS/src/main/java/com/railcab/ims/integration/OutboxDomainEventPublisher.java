package com.railcab.ims.integration;

import java.time.Instant;
import java.util.UUID;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.annotation.Primary;
import org.springframework.stereotype.Component;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.ims.ledger.DomainEventPublisher;

/**
 * §5.13 FR-INT-002: the real (durable-outbox-backed) {@code DomainEventPublisher}, replacing
 * {@code ledger.LoggingDomainEventPublisher} as the active implementation everywhere it's injected
 * (constructor injection of the plain {@code DomainEventPublisher} interface resolves to whichever
 * bean is {@code @Primary} — this one — with no changes needed in any of the calling modules).
 * Still logs, for local visibility, in addition to persisting.
 */
@Primary
@Component
public class OutboxDomainEventPublisher implements DomainEventPublisher {

    private static final Logger log = LoggerFactory.getLogger(OutboxDomainEventPublisher.class);

    private final OutboxEventRepository repository;
    private final ObjectMapper objectMapper;

    public OutboxDomainEventPublisher(OutboxEventRepository repository, ObjectMapper objectMapper) {
        this.repository = repository;
        this.objectMapper = objectMapper;
    }

    @Override
    public void publish(String eventType, String key, Object payload) {
        String payloadJson;
        try {
            payloadJson = objectMapper.writeValueAsString(payload);
        } catch (Exception e) {
            payloadJson = String.valueOf(payload);
        }
        repository.append(OutboxEvent.builder()
                .id(UUID.randomUUID().toString())
                .eventType(eventType)
                .aggregateKey(key)
                .payloadJson(payloadJson)
                .occurredAt(Instant.now())
                .build());
        log.info("domain-event type={} key={}", eventType, key);
    }
}
