package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.CommissionStatus;
import com.matrimonial.api.domain.franchise.ProposalStage;

import java.time.Instant;
import java.time.LocalDate;

/** A proposal and where it stands. */
public record FranchiseProposalResponse(
        String id,
        String franchiseId,
        String franchiseBId,
        FranchiseProposalSide sideA,
        FranchiseProposalSide sideB,
        ProposalStage stage,
        Instant meetingAt,
        String meetingVenue,
        LocalDate weddingDate,
        String declineReason,
        Instant confirmedAAt,
        Instant confirmedBAt,
        CommissionStatus commissionStatus,
        String commissionError,
        Instant createdAt,
        Instant updatedAt) {
}
