package com.railcab.ims.receiving;

import java.util.ArrayList;
import java.util.List;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.ReceiptSourceType;
import com.railcab.ims.enums.ImsEnums.ReceiptState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.3 Goods receipt & putaway (RCV). Process: ASN received → Appointment & dock → Unload & count
 * → Inspect/QA → Post receipt → Directed putaway → Close & reconcile.
 *
 * <p><b>Scope note:</b> no EDI 856/ASN consumption exists (FR-RCV-002 — INT module, not built), so
 * every receipt starts at {@code ARRIVED} rather than a pre-built {@code EXPECTED} state, and
 * {@code expectedQuantity} on each line is caller-supplied rather than ASN-derived. Cross-dock
 * (FR-RCV-010), photographic evidence (FR-RCV-011), and label printing (FR-RCV-016) are not built.
 * Landed cost apportionment (FR-RCV-012) is a simple value-weighted split, not the full
 * value/weight/volume-selectable apportionment the FSD describes.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class ReceiptDocument {

    private String id;
    private String reference;
    private ReceiptSourceType sourceType;
    private String sourceRef;
    private String legalEntityId;
    private String siteId;
    private String supplierRef;
    /** Required and audited when sourceType == BLIND (FR-RCV-001). */
    private String blindReason;
    private String blindApprover;

    @Builder.Default
    private ReceiptState state = ReceiptState.ARRIVED;

    @Builder.Default
    private List<ReceiptLine> lines = new ArrayList<>();

    /** Set once {@link #state} reaches POSTED — the ledger MovementSet this receipt posted. */
    private String movementSetId;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;
}
