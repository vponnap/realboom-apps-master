package com.railcab.ims.integration.persistence.mongo;

import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.integration.DeadLetterMessage}.
 * Mapped to/from the domain class by {@code DeadLetterMessageMongoRepositoryAdapter}.
 */
@Document(collection = "dead_letter_messages")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class DeadLetterMessageDocument {

    @Id
    private String id;

    private String sourceInterface;
    private String payload;
    private String errorReason;
    private Instant receivedAt;
    private int retryCount;
    private boolean resolved;
}
