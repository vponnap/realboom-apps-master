package com.matrimonial.api.dto.franchise;

/**
 * The agent who brought a customer in, so the other side's agent knows whom to call. Only staff-facing screens carry it; a customer
 * never sees another customer's agent.
 */
public record FranchiseAgentContact(String agentUserId, String email, String phoneNumber) {
}
