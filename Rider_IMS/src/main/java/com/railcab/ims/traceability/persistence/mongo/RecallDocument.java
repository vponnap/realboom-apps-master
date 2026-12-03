package com.railcab.ims.traceability.persistence.mongo;

import java.time.Instant;
import java.util.HashSet;
import java.util.Set;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.enums.ImsEnums.RecallStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.traceability.Recall}. No
 * {@code AuditInfo} field — Recall carries its own plain opened/closed by/at fields instead.
 * Mapped to/from the domain class by {@code RecallMongoRepositoryAdapter}.
 */
@Document(collection = "recalls")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecallDocument {

    @Id
    private String id;

    private String reason;

    @Builder.Default
    private Set<String> lotIds = new HashSet<>();

    private RecallStatus status;

    private String openedBy;
    private Instant openedAt;
    private String closedBy;
    private Instant closedAt;
}
