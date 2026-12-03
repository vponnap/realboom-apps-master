package com.matrimonial.api.dto.franchise;

/**
 * One side of a proposal as the agent's screens show it (no contact details of the customer). {@code agent} is the person who
 * brought the customer in, the one to call about them; it is filled on a single proposal, not on the list.
 */
public record FranchiseProposalSide(String profileId, String fullName, String city, FranchiseAgentContact agent) {
}
