package com.matrimonial.api.dto.franchise;

import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnswerChannel;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.AnsweredBy;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.ConsentMode;
import com.matrimonial.api.domain.franchise.FranchiseMatrimonyEnums.Side;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

/**
 * One family's confirmation that the marriage is fixed, as the agent records it: which side, who gave it, how, and the proof
 * (a signed form needs the scanned form). When both sides have confirmed the proposal is CONFIRMED and the success fee is booked.
 */
public record FranchiseProposalConfirmRequest(
        @NotNull Side side,
        @NotNull AnsweredBy answeredBy,
        AnswerChannel channel,
        @NotNull ConsentMode mode,
        @Size(max = 100) String evidenceDocumentId) {
}
