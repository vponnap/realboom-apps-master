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
import java.time.Instant;
import java.util.UUID;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

/** Persistence form of {@link com.matrimonial.api.domain.franchise.FranchiseProposalEvent} (table franchise_proposal_events). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Entity
@Table(name = "franchise_proposal_events", indexes = {
        @Index(name = "idx_franchise_proposal_events_proposal_id", columnList = "proposal_id")
})
public class FranchiseProposalEventEntity {
    @Id
    private String id;

    @Column(length = 255, nullable = false)
    private String proposalId;

    @Column(length = 64, nullable = false)
    private String tenantId;

    @Enumerated(EnumType.STRING)
    @Column()
    private ProposalStage fromStage;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ProposalStage toStage;

    @Column(length = 255, nullable = false)
    private String actorUserId;

    @Enumerated(EnumType.STRING)
    @Column()
    private FranchiseMatrimonyEnums.AnsweredBy answeredBy;

    @Enumerated(EnumType.STRING)
    @Column()
    private FranchiseMatrimonyEnums.AnswerChannel channel;

    @Column(length = 500)
    private String reason;

    @Column(length = 1000)
    private String note;

    @Column(nullable = false)
    private Instant at;

    @PrePersist
    void ensureId() {
        if (id == null) {
            id = UUID.randomUUID().toString();
        }
    }
}
