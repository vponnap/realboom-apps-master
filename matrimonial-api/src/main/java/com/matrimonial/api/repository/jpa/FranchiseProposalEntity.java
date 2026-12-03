package com.matrimonial.api.repository.jpa;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums;
import com.matrimonial.api.domain.franchise.ProposalStage;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Index;
import jakarta.persistence.PrePersist;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Persistence form of {@link com.matrimonial.api.domain.franchise.FranchiseProposal} (table franchise_proposals). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "franchise_proposals", indexes = {
        @Index(name = "idx_franchise_proposals_tenant_id", columnList = "tenant_id"),
        @Index(name = "idx_franchise_proposals_franchise_id", columnList = "franchise_id"),
        @Index(name = "idx_franchise_proposals_franchise_b_id", columnList = "franchise_b_id"),
        @Index(name = "idx_franchise_proposals_profile_a_id", columnList = "profile_a_id"),
        @Index(name = "idx_franchise_proposals_profile_b_id", columnList = "profile_b_id"),
        @Index(name = "idx_franchise_proposals_stage", columnList = "stage")
})
public class FranchiseProposalEntity {
    @Id
    private String id;

    @Column(length = 64, nullable = false)
    private String tenantId;

    @Column(length = 64)
    private String franchiseId;

    @Column(name = "franchise_b_id", length = 64)
    private String franchiseBId;

    @Column(name = "profile_a_id", length = 255, nullable = false)
    private String profileAId;

    @Column(name = "profile_b_id", length = 255, nullable = false)
    private String profileBId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProposalStage stage;

    @Column()
    private Instant meetingAt;

    @Column(length = 300)
    private String meetingVenue;

    @Column()
    private LocalDate weddingDate;

    @Column(length = 500)
    private String declineReason;

    @Column(name = "confirmed_a_at")
    private Instant confirmedAAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "confirmed_a_mode", length = 30)
    private FranchiseMatrimonyEnums.ConsentMode confirmedAMode;

    @Column(name = "confirmed_a_evidence", length = 100)
    private String confirmedAEvidence;

    @Column(name = "confirmed_b_at")
    private Instant confirmedBAt;

    @Enumerated(EnumType.STRING)
    @Column(name = "confirmed_b_mode", length = 30)
    private FranchiseMatrimonyEnums.ConsentMode confirmedBMode;

    @Column(name = "confirmed_b_evidence", length = 100)
    private String confirmedBEvidence;

    @Enumerated(EnumType.STRING)
    @Column(length = 30)
    private FranchiseMatrimonyEnums.CommissionStatus commissionStatus;

    @Column(length = 500)
    private String commissionError;

    private Instant commissionPostedAt;

    private Instant meetingReminderSentAt;

    private Instant firstResponseDueAt;

    private Instant slaBreachNotifiedAt;

    @Column(length = 255, nullable = false)
    private String createdBy;

    @Column(nullable = false)
    private Instant createdAt;

    @Column(nullable = false)
    private Instant updatedAt;

    @Version
    private Long version;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
