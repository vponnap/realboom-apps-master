package com.railcab.ims.traceability;

import java.time.LocalDate;
import java.util.HashSet;
import java.util.Set;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.LotQualityStatus;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §4.5 {@code Lot} — "A batch of an item with shared manufacture and expiry attributes."
 * {@code id} is the composite key {@code itemId + ":" + lotNumber} (FR-TRC: "lot_number unique per
 * item", not globally).
 *
 * <p>Auto-provisioned by the ledger the first time a movement references a lot number the system
 * hasn't seen for that item (see {@code ledger.TrackingPort}), then enriched/held/released here.
 *
 * <p>Pure domain model — no persistence annotations.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class Lot {

    private String id;
    private String itemId;
    private String lotNumber;

    private LocalDate manufactureDate;
    private LocalDate expiryDate;

    @Builder.Default
    private LotQualityStatus qualityStatus = LotQualityStatus.UNRESTRICTED;

    private String supplierLot;
    private String coaDocumentRef;

    /** FR-TRC-002: genealogy for repacked/reworked/blended lots. */
    @Builder.Default
    private Set<String> parentLotIds = new HashSet<>();

    /** Set while an open recall's scope includes this lot (BR-043: hard-blocks every movement). */
    private String recallId;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;

    public static String idOf(String itemId, String lotNumber) {
        return itemId + ":" + lotNumber;
    }

    /** BR-043: a lot on recall hold cannot be allocated, picked, packed, shipped, or transferred anywhere. */
    public boolean isBlockedForMovement() {
        return recallId != null || qualityStatus == LotQualityStatus.HOLD || qualityStatus == LotQualityStatus.REJECTED;
    }

    /** BR-014/FR-TRC-007: FEFO allocation eligibility. */
    public boolean isAllocatable(LocalDate asOf) {
        return !isBlockedForMovement()
                && qualityStatus != LotQualityStatus.QUARANTINE
                && (expiryDate == null || expiryDate.isAfter(asOf));
    }
}
