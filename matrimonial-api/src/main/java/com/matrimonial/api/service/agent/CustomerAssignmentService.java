package com.matrimonial.api.service.agent;

import com.matrimonial.api.domain.CustomerAgentAssignment;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.domain.Referral;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.exception.AgentNotFoundException;
import com.matrimonial.api.repository.CustomerAgentAssignmentRepository;
import com.matrimonial.api.repository.ReferralRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.franchise.FranchiseCustomerAccess;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.Objects;
import java.util.Set;

/**
 * Keeps track of which agent manages which customer: set when an agent onboards a customer, and changed when a franchise person
 * (or HQ) moves a customer to another agent, or to the franchise pool when their agent has left. Every read and write is limited
 * to the caller's organization, and a franchise person only reaches customers of their own franchises.
 */
@Service
@RequiredArgsConstructor
public class CustomerAssignmentService {

    private final CustomerAgentAssignmentRepository assignments;
    private final ReferralRepository referrals;
    private final UserRepository users;
    private final FranchiseCustomerAccess access;

    /** Records the agent who just onboarded the customer as their managing agent. */
    public CustomerAgentAssignment assignOnboarded(String tenantId, String customerUserId, String agentUserId, String franchiseId) {
        return upsert(tenantOrLegacy(tenantId), customerUserId, agentUserId, franchiseId, agentUserId,
                CustomerAssignmentConstants.REASON_ONBOARDED);
    }

    /**
     * Moves one customer to {@code toAgentUserId}, or to the franchise pool when it is null.
     *
     * @throws com.matrimonial.api.exception.CustomerNotFoundException when the caller may not reach the customer
     * @throws AgentNotFoundException when the new agent is not an agent of the same organization
     */
    public CustomerAgentAssignment reassignCustomer(String tenantId, String actorUserId, String customerUserId,
                                                    String toAgentUserId, String reason) {
        User customer = access.requireUser(tenantId, customerUserId);
        requireAgentOrPool(tenantId, toAgentUserId);
        return upsert(tenantOrLegacy(tenantId), customerUserId, toAgentUserId, customer.getFranchiseId(), actorUserId,
                reasonOrDefault(reason));
    }

    /**
     * Moves every customer of {@code fromAgentUserId} that the caller may reach to another agent (or the pool). Customers that
     * only have an agent referral, from before assignments existed, are included. Returns how many were moved.
     */
    public int reassignAgentCustomers(String tenantId, String actorUserId, String fromAgentUserId, String toAgentUserId, String reason) {
        requireAgentOrPool(tenantId, toAgentUserId);
        if (Objects.equals(fromAgentUserId, toAgentUserId)) {
            return 0;
        }
        int moved = 0;
        for (String customerId : customerIdsOf(tenantId, fromAgentUserId)) {
            User customer = users.findById(customerId).orElse(null);
            if (customer == null || !sameTenant(customer, tenantId) || !access.allowsFranchise(customer.getFranchiseId())) {
                continue;
            }
            upsert(tenantOrLegacy(tenantId), customerId, toAgentUserId, customer.getFranchiseId(), actorUserId,
                    reasonOrDefault(reason));
            moved++;
        }
        return moved;
    }

    /**
     * The customers an agent manages: those assigned to them, plus customers who only have an agent referral (added before
     * assignments existed). The caller is responsible for limiting what is shown to the franchises they may reach.
     */
    public Set<String> customerIdsOf(String tenantId, String agentUserId) {
        Set<String> customerIds = new LinkedHashSet<>();
        assignments.findByTenantIdAndAgentUserId(tenantOrLegacy(tenantId), agentUserId)
                .forEach(a -> customerIds.add(a.getCustomerUserId()));
        referrals.findByAgentUserId(agentUserId).stream()
                .map(Referral::getReferredUserId)
                .filter(id -> assignments.findByCustomerUserId(id).isEmpty())
                .forEach(customerIds::add);
        return customerIds;
    }

    private CustomerAgentAssignment upsert(String tenantId, String customerUserId, String agentUserId, String franchiseId,
                                           String actorUserId, String reason) {
        CustomerAgentAssignment current = assignments.findByCustomerUserId(customerUserId)
                .orElseGet(() -> CustomerAgentAssignment.builder().customerUserId(customerUserId).build());
        current.setPreviousAgentUserId(current.getAgentUserId());
        current.setTenantId(tenantId);
        current.setAgentUserId(agentUserId);
        current.setFranchiseId(franchiseId);
        current.setAssignedAt(Instant.now());
        current.setAssignedBy(actorUserId);
        current.setReason(reason);
        return assignments.save(current);
    }

    private void requireAgentOrPool(String tenantId, String agentUserId) {
        if (agentUserId == null || agentUserId.isBlank()) {
            return;
        }
        User agent = users.findById(agentUserId).orElseThrow(AgentNotFoundException::new);
        boolean isAgent = agent.getRoles() != null && agent.getRoles().contains(DomainEnums.Role.AGENT);
        if (!isAgent || !sameTenant(agent, tenantId)) {
            throw new AgentNotFoundException();
        }
    }

    private static boolean sameTenant(User user, String tenantId) {
        return Objects.equals(blankToNull(user.getTenantId()), blankToNull(tenantId));
    }

    private static String tenantOrLegacy(String tenantId) {
        return blankToNull(tenantId) != null ? tenantId : CustomerAssignmentConstants.LEGACY_TENANT;
    }

    private static String reasonOrDefault(String reason) {
        return blankToNull(reason) != null ? reason.trim() : CustomerAssignmentConstants.REASON_REASSIGNED;
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
