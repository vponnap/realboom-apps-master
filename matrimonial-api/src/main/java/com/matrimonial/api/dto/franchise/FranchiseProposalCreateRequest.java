package com.matrimonial.api.dto.franchise;

import jakarta.validation.constraints.NotBlank;

/** Starts a proposal: the customer who is shown first (A) and the customer shown to them (B). */
public record FranchiseProposalCreateRequest(
        @NotBlank String profileAId,
        @NotBlank String profileBId) {
}
