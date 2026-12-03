package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnswerChannel;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnsweredBy;
import com.matrimonial.api.domain.franchise.ProposalStage;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.time.Instant;
import java.time.LocalDate;

/**
 * One step the agent records: the stage the proposal moves to, who answered and how, and what the stage needs (a reason to
 * decline, a time and place for a meeting).
 */
public record FranchiseProposalStepRequest(
        @NotNull ProposalStage stage,
        AnsweredBy answeredBy,
        AnswerChannel channel,
        @Size(max = 500) String reason,
        @Size(max = 1000) String note,
        Instant meetingAt,
        @Size(max = 300) String meetingVenue,
        LocalDate weddingDate) {
}
