package com.railcab.ims.replenishment.persistence.mongo;

import java.math.BigDecimal;

import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.mapping.Document;

import com.railcab.ims.common.persistence.mongo.AuditInfoDocument;
import com.railcab.ims.enums.ImsEnums.ProposalStatus;
import com.railcab.ims.enums.ImsEnums.ProposalType;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * MongoDB-specific persistence shape for {@link com.railcab.ims.replenishment.ReplenishmentProposal}.
 * Mapped to/from the domain class by {@code ReplenishmentProposalMongoRepositoryAdapter}.
 */
@Document(collection = "replenishment_proposals")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReplenishmentProposalDocument {

    @Id
    private String id;

    private String itemId;
    private String siteId;
    private String policyId;

    private ProposalType proposalType;
    /** Set only for TRANSFER proposals — the site stock would come from. */
    private String sourceSiteId;

    private BigDecimal onHand;
    private BigDecimal reserved;
    private BigDecimal available;
    private BigDecimal safetyStock;
    private BigDecimal reorderThreshold;
    private BigDecimal netRequirement;
    private BigDecimal proposedQuantity;

    private ProposalStatus status;

    private String plannerNotes;
    private String releasedTransferId;

    private int version;

    private AuditInfoDocument audit;
}
