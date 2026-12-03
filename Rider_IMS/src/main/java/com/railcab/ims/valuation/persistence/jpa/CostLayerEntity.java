package com.railcab.ims.valuation.persistence.jpa;

import java.math.BigDecimal;
import java.time.Instant;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.valuation.CostLayer}.
 * Mapped to/from the domain class by {@code CostLayerJpaRepositoryAdapter}.
 *
 * <p>{@code id} is sized generously (200) because layer ids aren't uniformly ULIDs — the
 * weighted-average and standard-cost representations use composite string ids
 * ({@code "WAVG:" + itemId + ":" + legalEntityId + [":" + siteId]}, {@code "STD:" + itemId + ":"
 * + legalEntityId}; see {@code CostingPortAdapter}).
 */
@Entity
@Table(name = "cost_layers")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CostLayerEntity {

    @Id
    @Column(length = 200)
    private String id;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(name = "site_id", length = 36)
    private String siteId;

    @Column(name = "serial_number", length = 50)
    private String serialNumber;

    @Column(name = "received_at")
    private Instant receivedAt;

    @Column(name = "original_quantity", precision = 18, scale = 6)
    private BigDecimal originalQuantity;

    @Column(name = "remaining_quantity", precision = 18, scale = 6)
    private BigDecimal remainingQuantity;

    @Column(name = "unit_cost", precision = 18, scale = 4)
    private BigDecimal unitCost;

    @Column(length = 3)
    private String currency;

    @Column(name = "source_movement_id", length = 26)
    private String sourceMovementId;

    @Column(nullable = false)
    private int version;
}
