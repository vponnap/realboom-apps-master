package com.matrimonial.api.dto.franchise;

/**
 * One customer of the organization found by an agent who is choosing the other side of a proposal. No phone or email of the
 * customer: the agent reaches them through that customer's own agent ({@code agent}).
 */
public record CustomerLookupResponse(
        String profileId,
        String fullName,
        String city,
        Integer age,
        String franchiseId,
        boolean consentGiven,
        FranchiseAgentContact agent) {
}
