package com.matrimonial.api.service.engagement;

import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.dto.franchise.FranchiseAgentContact;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import java.util.Comparator;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

/**
 * Who brought a customer in. When an agent adds a customer the agent's user id is kept on the customer's referral
 * ({@link Referral#getAgentUserId()}); that agent is the one to call about the customer, and the one told when the customer asks
 * to be introduced to someone. A customer who signed up without an agent has none.
 */
@Component
@RequiredArgsConstructor
public class CustomerAgentDirectory {

    private final ReferralRepository referrals;
    private final com.matrimonial.api.repository.CustomerAgentAssignmentRepository assignments;
    private final UserRepository users;

    /** The user id of the agent who added the customer (the earliest one if several), if any. */
    public Optional<String> agentUserIdOf(String customerUserId) {
        if (customerUserId == null) {
            return Optional.empty();
        }
        // The assignment is the source of truth; a customer in the franchise pool has no agent (null agent id).
        Optional<com.matrimonial.api.domain.CustomerAgentAssignment> assignment = assignments.findByCustomerUserId(customerUserId);
        if (assignment.isPresent()) {
            return Optional.ofNullable(assignment.get().getAgentUserId()).filter(id -> !id.isBlank());
        }
        // Customers onboarded before assignments existed (and not backfilled) are still found through their referral.
        return referrals.findByReferredUserId(customerUserId).stream()
                .filter(r -> r.getAgentUserId() != null && !r.getAgentUserId().isBlank())
                .min(Comparator.comparing(Referral::getCreatedAt))
                .map(Referral::getAgentUserId);
    }

    /** How to reach the customer's agent, if the customer has one. */
    public Optional<FranchiseAgentContact> agentOf(String customerUserId) {
        return agentUserIdOf(customerUserId).map(agentId -> users.findById(agentId)
                .map(agent -> new FranchiseAgentContact(agentId, agent.getEmail(), agent.getPhoneNumber()))
                .orElse(new FranchiseAgentContact(agentId, null, null)));
    }
}
