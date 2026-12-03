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
 * MongoDB-specific persistence shape for {@link com.railcab.ims.valuation.CostLayer}.
 * Mapped to/from the domain class by {@code CostLayerMongoRepositoryAdapter}.
 */
@Document(collection = "cost_layers")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CostLayerDocument {

    @Id
    private String id;

    private String itemId;
    private String legalEntityId;
    private String siteId;
    private String serialNumber;
    private Instant receivedAt;
    private BigDecimal originalQuantity;
    private BigDecimal remainingQuantity;
    private BigDecimal unitCost;
    private String currency;
    private String sourceMovementId;
    private int version;
}
