package com.railcab.ims.valuation.persistence.jpa;

import java.math.BigDecimal;
import java.time.LocalDate;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.valuation.StandardCost}.
 * Mapped to/from the domain class by {@code StandardCostJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "standard_costs")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class StandardCostEntity {

    @Id
    @Column(length = 100)
    private String id;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(name = "legal_entity_id", nullable = false, length = 36)
    private String legalEntityId;

    @Column(nullable = false, precision = 18, scale = 4)
    private BigDecimal cost;

    @Column(length = 3)
    private String currency;

    @Column(name = "effective_from")
    private LocalDate effectiveFrom;

    @Column(nullable = false)
    private int version;
}
