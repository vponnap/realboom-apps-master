package com.railcab.ims.counting;

import java.math.BigDecimal;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.CountState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.7 Cycle counting & physical inventory (CNT) — one item at one location per count document
 * (a "count everything at this location" request is the caller's job to fan out into one document
 * per item present; this keeps the aggregate itself simple).
 *
 * <p>§6.6 state machine: PLANNED → ASSIGNED → COUNTING → COUNTED → {RECOUNT, PENDING_APPROVAL,
 * MATCHED} → RECOUNT → COUNTED again → PENDING_APPROVAL → {APPROVED → POSTED, REJECTED}.
 *
 * <p><b>Scope note:</b> operates in "dynamic reconciliation" mode only (§FR-CNT-005) — expected
 * quantity is recomputed live from the ledger at submission time rather than freezing the location
 * against movement (frozen mode, BR-035, would need a new cross-module lock port not built here).
 * Lot/serial-level mismatch detail (FR-CNT-008) and full physical-inventory tag control
 * (FR-CNT-009) are not built — only total on-hand quantity is compared.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class CountDocument {

    private String id;
    private String legalEntityId;
    private String siteId;
    private String locationId;
    private String itemId;

    @Builder.Default
    private CountState state = CountState.PLANNED;

    private String assignedTo;
    private String countedBy;
    private BigDecimal countedQuantity;
    private BigDecimal expectedQuantityAtSubmit;
    private BigDecimal variance;
    private String rootCauseCode;
    private String approvedBy;
    private String movementSetId;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;
}
