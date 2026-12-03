package com.railcab.ims.valuation.persistence.mongo;

import java.math.BigDecimal;
import java.time.Instant;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.valuation.PurchasePriceVariance}.
 * Mapped to/from the domain class by {@code PurchasePriceVarianceMongoRepositoryAdapter}.
 */
@Document(collection = "purchase_price_variances")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class PurchasePriceVarianceDocument {

    @Id
    private String id;

    private String itemId;
    private String legalEntityId;
    private BigDecimal quantity;
    private BigDecimal standardCost;
    private BigDecimal actualCost;
    private BigDecimal variance;
    private String sourceMovementId;
    private Instant occurredAt;
}
