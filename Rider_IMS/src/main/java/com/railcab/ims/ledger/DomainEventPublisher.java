package com.railcab.ims.ledger;

/**
 * §9.5 published events (e.g. {@code stock.changed}, {@code availability.changed}). Deliberately a
 * thin port: the durable, replayable event bus (FR-INT-002 — "at-least-once delivery and consumer
 * replay") is the INT module's own phase of work. The default adapter only logs, so the ledger's
 * write path never depends on a broker being up; swap in a real adapter (Kafka/Redis Streams,
 * matching the platform's SearchAPI stream convention) when INT ships.
 */
public interface DomainEventPublisher {
    void publish(String eventType, String key, Object payload);
}
