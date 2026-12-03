package com.matrimonial.api.repository.document;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums;
import com.matrimonial.api.domain.franchise.ProposalStage;
import java.time.Instant;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.springframework.data.annotation.Id;
import org.springframework.data.mongodb.core.index.Indexed;
import org.springframework.data.mongodb.core.mapping.Document;

/** Persistence form of {@link com.matrimonial.api.domain.franchise.FranchiseProposalEvent} (collection franchise_proposal_events). */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
@Document(collection = "franchise_proposal_events")
public class FranchiseProposalEventDocument {
    @Id
    private String id;

    @Indexed
    private String proposalId;

    private String tenantId;

    private ProposalStage fromStage;

    private ProposalStage toStage;

    private String actorUserId;

    private FranchiseMatrimonyEnums.AnsweredBy answeredBy;

    private FranchiseMatrimonyEnums.AnswerChannel channel;

    private String reason;

    private String note;

    private Instant at;
}
