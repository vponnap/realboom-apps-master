package com.railcab.ims.valuation;

import java.math.BigDecimal;
import java.time.Instant;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.1 {@code CostLayer} — "A tranche of received quantity at a unit cost, consumed by the cost
 * method." Created by {@code ledger.CostingPort.onReceipt}; consumed FIFO/LIFO/weighted-average/
 * standard by {@link ValuationService} on every issue-shaped movement (BR-051: "consumed strictly
 * in method order; manual layer selection only for specific identification").
 *
 * <p>Weighted-average doesn't keep discrete tranches in the usual sense — {@link ValuationService}
 * represents it as a single, continually-reblended layer per (item, entity, site) instead of one
 * row per receipt; see its class comment.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class CostLayer {
    private String id;
    private String itemId;
    private String legalEntityId;
    private String siteId;
    /** Set only for specific-identification consumption of a serialized item. */
    private String serialNumber;
    private Instant receivedAt;
    private BigDecimal originalQuantity;
    private BigDecimal remainingQuantity;
    private BigDecimal unitCost;
    private String currency;
    private String sourceMovementId;
    @Builder.Default
    private int version = 0;
}
