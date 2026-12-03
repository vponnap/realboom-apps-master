package com.railcab.ims.common.persistence.mongo;

import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * Mongo nested shape for {@link com.railcab.ims.common.AuditInfo}, shared by every aggregate
 * document that carries an {@code audit} field (LegalEntityDocument, LocationDocument,
 * ItemDocument). Spring Data Mongo maps this as an embedded object with no annotations required.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AuditInfoDocument {

    private String createdBy;
    private Instant createdAt;
    private String updatedBy;
    private Instant updatedAt;
}
