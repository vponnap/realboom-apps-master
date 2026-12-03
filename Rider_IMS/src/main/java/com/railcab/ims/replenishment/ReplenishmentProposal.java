package com.railcab.ims.replenishment;

import java.math.BigDecimal;

import com.railcab.ims.common.AuditInfo;
import com.railcab.ims.enums.ImsEnums.ProposalStatus;
import com.railcab.ims.enums.ImsEnums.ProposalType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * §5.8 FR-RPL-004/006: a purchase or transfer proposal, with every input to the calculation
 * retained so the proposal is fully explainable (demand, on-hand, reserved, safety stock, net
 * requirement all reconcile arithmetically to the proposed quantity, per FR-RPL-006's acceptance
 * criterion).
 */
@Data
@Builder(toBuilder = true)
@NoArgsConstructor
@AllArgsConstructor
public class ReplenishmentProposal {

    private String id;
    private String itemId;
    private String siteId;
    private String policyId;

    @Builder.Default
    private ProposalType proposalType = ProposalType.PURCHASE;
    /** Set only for TRANSFER proposals — the site stock would come from. */
    private String sourceSiteId;

    private BigDecimal onHand;
    private BigDecimal reserved;
    private BigDecimal available;
    private BigDecimal safetyStock;
    private BigDecimal reorderThreshold;
    private BigDecimal netRequirement;
    private BigDecimal proposedQuantity;

    @Builder.Default
    private ProposalStatus status = ProposalStatus.PROPOSED;

    private String plannerNotes;
    private String releasedTransferId;

    @Builder.Default
    private int version = 0;

    private AuditInfo audit;
}
