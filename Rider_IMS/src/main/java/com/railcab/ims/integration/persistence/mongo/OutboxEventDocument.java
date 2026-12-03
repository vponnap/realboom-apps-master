package com.railcab.ims.integration.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.integration.OutboxEvent}.
 * Mapped to/from the domain class by {@code OutboxEventMongoRepositoryAdapter}.
 */
@Document(collection = "outbox_events")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class OutboxEventDocument {

    @Id
    private String id;

    private String eventType;
    private String aggregateKey;
    private String payloadJson;

    @Indexed
    private Instant occurredAt;
}
