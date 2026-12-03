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
 * JPA-specific persistence shape for {@link com.railcab.ims.valuation.PurchasePriceVariance}.
 * Mapped to/from the domain class by {@code PurchasePriceVarianceJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "purchase_price_variances")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchasePriceVarianceEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(precision = 18, scale = 6)
    private BigDecimal quantity;

    @Column(name = "standard_cost", precision = 18, scale = 4)
    private BigDecimal standardCost;

    @Column(name = "actual_cost", precision = 18, scale = 4)
    private BigDecimal actualCost;

    @Column(precision = 18, scale = 4)
    private BigDecimal variance;

    @Column(name = "source_movement_id", length = 26)
    private String sourceMovementId;

    @Column(name = "occurred_at")
    private Instant occurredAt;
}
