package com.matrimonial.api.domain.franchise;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.Instant;

/** One recorded step of a proposal: who the agent says answered, how, what was decided and why. Never changed or deleted. */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class FranchiseProposalEvent {
    private String id;
    private String proposalId;
    private String tenantId;
    private ProposalStage fromStage;
    private ProposalStage toStage;
    /** The agent (staff user) who recorded the step. */
    private String actorUserId;
    private FranchiseMatrimonyEnums.AnsweredBy answeredBy;
    private FranchiseMatrimonyEnums.AnswerChannel channel;
    private String reason;
    private String note;
    private Instant at;
}
