package com.railcab.ims.integration;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.13/§9.5 FR-INT-002: "Publish domain events to a durable bus with at-least-once delivery and
 * consumer replay." No external broker (Kafka/RabbitMQ/Redis Streams) is wired into this project,
 * so this is a durable outbox in the same database instead: every event ever published through
 * {@link OutboxDomainEventPublisher} is appended here and stays queryable forever (bounded only by
 * FR-INT-002's 30-day replay requirement, enforced at query time, not by deleting older rows).
 * "Delivery" in the at-least-once sense is left to whatever polls {@code GET /v1/integration/events}
 * — there is no push mechanism to a specific external subscriber, since none is configured.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxEvent {
    private String id;
    private String eventType;
    private String aggregateKey;
    private String payloadJson;
    private Instant occurredAt;
}
