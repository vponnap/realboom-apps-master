package com.railcab.ims.returns;

import java.math.BigDecimal;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.ReturnDisposition;
import com.railcab.ims.enums.ImsEnums.ReturnGrade;
import com.railcab.ims.enums.ImsEnums.ReturnState;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.9 Returns & RMA (RTN). Process: RMA request → Authorise → Receive to returns bay → Inspect &
 * grade → Disposition → Credit/replace.
 *
 * <p><b>Scope note:</b> return-window/warranty eligibility (FR-RTN-002) is asserted by the caller
 * (an {@code eligibilityOverride} flag) rather than derived live from a shipment date, since this
 * phase has no promised/shipped-date lookup wired in for that check. Refurbishment as a full work
 * order consuming components (FR-RTN-007) is not built — REFURBISH/REPAIR dispositions just record
 * the outcome without a component-consumption workflow. Return-rate reporting (FR-RTN-011) is
 * deferred to RPT.
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class ReturnOrder {

    private String id;

    /** Set when this return is against a known shipment; null for FR-RTN-003 unauthorised returns pending ID. */
    private String originalMovementSetId;

    private String legalEntityId;
    private String siteId;
    private String itemId;
    private BigDecimal quantity;
    private String lot;
    private String serial;

    private String customerRef;
    private String reasonCode;

    @Builder.Default
    private ReturnState state = ReturnState.REQUESTED;

    private String authorisedBy;

    private BigDecimal receivedQuantity;
    private String holdingLocationId;

    private ReturnGrade grade;
    private String gradedBy;

    private ReturnDisposition disposition;
    private String dispositionedBy;
    private String dispositionReason;
    private String dispositionMovementSetId;

    @Builder.Default
    private boolean creditTriggered = false;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;
}
