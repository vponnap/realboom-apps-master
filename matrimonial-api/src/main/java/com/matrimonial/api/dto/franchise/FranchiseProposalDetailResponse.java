package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.ProposalStage;

import java.util.List;

/** A proposal with its recorded steps, and the stages it may move to next (what the screen offers). */
public record FranchiseProposalDetailResponse(
        FranchiseProposalResponse proposal,
        List<FranchiseProposalEventResponse> events,
        List<ProposalStage> allowedNext) {
}
