package com.railcab.wallet.domain.model;

import java.time.Instant;
import java.util.Map;
import java.util.UUID;

/**
 * A domain event written in the same transaction as the change it describes and relayed later.
 *
 * @param id          event id
 * @param eventType   event name, also the Kafka topic (e.g. {@code wallet-journal-posted})
 * @param aggregateId id of the journal, account, rule, ... the event is about
 * @param messageKey  partition key (the subject user id, for per-user ordering)
 * @param payload     event body (no secrets)
 * @param createdAt   creation time
 */
public record OutboxEvent(UUID id, String eventType, String aggregateId, String messageKey, Map<String, Object> payload,
                          Instant createdAt) {
}
