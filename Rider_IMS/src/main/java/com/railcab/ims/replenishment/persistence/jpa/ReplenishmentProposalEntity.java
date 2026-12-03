package com.railcab.ims.replenishment.persistence.jpa;

import java.math.BigDecimal;

import com.railcab.ims.common.persistence.jpa.AuditInfoEmbeddable;
import com.railcab.ims.enums.ImsEnums.ProposalStatus;
import com.railcab.ims.enums.ImsEnums.ProposalType;

import jakarta.persistence.Column;
import jakarta.persistence.Embedded;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/**
 * JPA-specific persistence shape for {@link com.railcab.ims.replenishment.ReplenishmentProposal}.
 * Mapped to/from the domain class by {@code ReplenishmentProposalJpaRepositoryAdapter}.
 */
@Entity
@Table(name = "replenishment_proposals")
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ReplenishmentProposalEntity {

    @Id
    @Column(length = 36)
    private String id;

    @Column(name = "item_id", nullable = false, length = 36)
    private String itemId;

    @Column(name = "site_id", nullable = false, length = 36)
    private String siteId;

    /** References {@code ReplenishmentPolicyEntity.id} ({@code itemId + ":" + siteId}), same length. */
    @Column(name = "policy_id", nullable = false, length = 100)
    private String policyId;

    @Enumerated(EnumType.STRING)
    @Column(name = "proposal_type", nullable = false, length = 20)
    private ProposalType proposalType;

    /** Set only for TRANSFER proposals — the site stock would come from. */
    @Column(name = "source_site_id", length = 36)
    private String sourceSiteId;

    @Column(name = "on_hand", precision = 18, scale = 6)
    private BigDecimal onHand;

    @Column(precision = 18, scale = 6)
    private BigDecimal reserved;

    @Column(precision = 18, scale = 6)
    private BigDecimal available;

    @Column(name = "safety_stock", precision = 18, scale = 6)
    private BigDecimal safetyStock;

    @Column(name = "reorder_threshold", precision = 18, scale = 6)
    private BigDecimal reorderThreshold;

    @Column(name = "net_requirement", precision = 18, scale = 6)
    private BigDecimal netRequirement;

    @Column(name = "proposed_quantity", precision = 18, scale = 6)
    private BigDecimal proposedQuantity;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false, length = 20)
    private ProposalStatus status;

    @Column(name = "planner_notes", length = 500)
    private String plannerNotes;

    @Column(name = "released_transfer_id", length = 36)
    private String releasedTransferId;

    @Column(nullable = false)
    private int version;

    @Embedded
    private AuditInfoEmbeddable audit;
}
