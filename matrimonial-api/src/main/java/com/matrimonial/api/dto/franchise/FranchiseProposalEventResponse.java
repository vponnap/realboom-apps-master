package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnswerChannel;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnsweredBy;
import com.matrimonial.api.domain.franchise.ProposalStage;

import java.time.Instant;

/** One recorded step of a proposal. */
public record FranchiseProposalEventResponse(
        ProposalStage fromStage,
        ProposalStage toStage,
        String actorUserId,
        AnsweredBy answeredBy,
        AnswerChannel channel,
        String reason,
        String note,
        Instant at) {
}
