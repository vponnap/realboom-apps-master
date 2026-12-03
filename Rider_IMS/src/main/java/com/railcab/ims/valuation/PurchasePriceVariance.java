package com.railcab.ims.valuation;

import java.math.BigDecimal;
import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** FR-VAL-005: PPV = (actual − standard) × quantity received, recorded whenever a STANDARD-costed item is received off-standard. */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class PurchasePriceVariance {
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
