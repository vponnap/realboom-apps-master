package com.railcab.ims.integration.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.integration.OutboxEvent}.
 * Mapped to/from the domain class by {@code OutboxEventJpaRepositoryAdapter}.
 *
 * <p>{@code occurredAt} is indexed: {@code OutboxEventRepository} orders/counts/filters by it on
 * every query (replay window, health check oldest-event lag).
 */
@Entity
@Table(name = "outbox_events",
        indexes = @Index(name = "ix_outbox_events_occurred_at", columnList = "occurred_at"))
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxEventEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "event_type", nullable = false, length = 100)
    private String eventType;

    @Column(name = "aggregate_key", length = 100)
    private String aggregateKey;

    @Column(name = "payload_json", columnDefinition = "TEXT")
    private String payloadJson;

    @Column(name = "occurred_at", nullable = false)
    private Instant occurredAt;
}
