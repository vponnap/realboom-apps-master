package com.railcab.ims.common.persistence.jpa;

import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Embeddable;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-embeddable shape for {@link com.railcab.ims.common.AuditInfo}, shared by every aggregate
 * entity that carries an {@code audit} field (LegalEntityEntity, LocationEntity, ItemEntity).
 * Mapped to/from the domain type by each aggregate's own JPA adapter.
 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Embeddable
public class AuditInfoEmbeddable {

    @Column(name = "created_by")
    private String createdBy;

    @Column(name = "created_at")
    private Instant createdAt;

    @Column(name = "updated_by")
    private String updatedBy;

    @Column(name = "updated_at")
    private Instant updatedAt;
}
