package com.railcab.ims.transfer;

import java.math.BigDecimal;
import java.time.Instant;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.TransferPriceMethod;
import com.railcab.ims.enums.ImsEnums.TransferState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.6 Inter-site transfers (TRF) — moves stock between two sites (possibly two legal entities)
 * without losing sight of it in transit, pricing it correctly when it crosses a legal boundary.
 *
 * <p>In-transit stock (§4.3 "in-transit virtual locations") is modeled as a real, lazily-created
 * {@code Location} of type TRANSIT at the origin site — see {@code TransferService}'s class
 * comment for why this was chosen over inventing a siteless virtual-location concept.
 *
 * <p><b>Scope note:</b> multi-leg transfers through a hub (FR-TRF-005), full customs/restricted-
 * item enforcement (FR-TRF-009 — Item has no commodity-code field yet), and in-transit shipment
 * redirect (the "recall an in-transit shipment to a different site" half of FR-TRF-008) are not
 * built. FX rate (FR-TRF-004) is caller-supplied at despatch, not sourced from a live rate service
 * (INT-011, not built). Transfer price under COST is caller-supplied rather than resolved live
 * from VAL's cost layers.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class TransferOrder {

    private String id;

    private String sourceEntityId;
    private String sourceSiteId;
    private String sourceLocationId;

    private String destEntityId;
    private String destSiteId;
    private String destLocationId;

    private String itemId;
    private BigDecimal quantity;
    private String lot;
    private String serial;

    @Builder.Default
    private TransferState state = TransferState.DRAFT;

    @Builder.Default
    private TransferPriceMethod priceMethod = TransferPriceMethod.NOT_APPLICABLE;
    private BigDecimal transferPrice;
    private String currency;
    private BigDecimal fxRate;

    private Instant despatchedAt;
    private Instant receivedAt;
    private String despatchMovementSetId;
    private String receiptMovementSetId;

    private BigDecimal actualReceivedQuantity;
    private boolean discrepancyNoted;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    public boolean isCrossEntity() {
        return destEntityId != null && !destEntityId.equals(sourceEntityId);
    }
}
