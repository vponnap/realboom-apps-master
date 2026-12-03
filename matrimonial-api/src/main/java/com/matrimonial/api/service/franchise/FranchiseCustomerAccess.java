package com.matrimonial.api.service.franchise;

import com.matrimonial.api.domain.Profile;
import com.matrimonial.api.domain.User;
import com.matrimonial.api.exception.CustomerNotFoundException;
import com.matrimonial.api.repository.ProfileRepository;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.OrganizationVisibility;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.util.List;
import java.util.Objects;

/**
 * Who may reach which customer in the franchise flow: only a customer of the caller's organization, and when the caller belongs
 * to franchises, only one of those franchises. Anything else looks exactly like a customer that does not exist.
 */
@Component
@RequiredArgsConstructor
public class FranchiseCustomerAccess {

    private final ProfileRepository profiles;
    private final UserRepository users;
    private final OrganizationVisibility visibility;
    private final com.matrimonial.api.service.engagement.CustomerAgentDirectory agents;
    private final com.matrimonial.api.config.FranchiseMatrimonyProperties properties;

    /** A customer's profile with the account that owns it. */
    public record Customer(Profile profile, User user) {
    }

    /** The customer behind the profile, or {@link CustomerNotFoundException} when the caller may not reach them. */
    public Customer require(String tenantId, String profileId) {
        Profile profile = profiles.findById(profileId).orElseThrow(CustomerNotFoundException::new);
        User user = users.findById(profile.getUserId()).orElseThrow(CustomerNotFoundException::new);
        if (!Objects.equals(blankToNull(user.getTenantId()), blankToNull(tenantId)) || !allowsFranchise(user.getFranchiseId())
                || !managedByCaller(user.getId())) {
            throw new CustomerNotFoundException();
        }
        return new Customer(profile, user);
    }

    /**
     * True unless the caller only works as an agent (owns no franchise) and the customer is not one they manage. A franchise owner, HQ
     * and a trusted service are never narrowed. Switched off with {@code app.franchise-matrimony.agent-scoping-enabled=false}.
     */
    public boolean managedByCaller(String customerUserId) {
        if (!properties.isAgentScopingEnabled() || !visibility.callerIsAgentOnly()) {
            return true;
        }
        return agents.agentUserIdOf(customerUserId).filter(agent -> agent.equals(visibility.callerUserId())).isPresent();
    }

    /** True unless the caller is limited to their own customers and neither side of a proposal is one of them. */
    public boolean managedByCaller(String profileAId, String profileBId) {
        if (!properties.isAgentScopingEnabled() || !visibility.callerIsAgentOnly()) {
            return true;
        }
        return java.util.stream.Stream.of(profileAId, profileBId).filter(Objects::nonNull)
                .map(id -> profiles.findById(id).map(Profile::getUserId).orElse(null))
                .anyMatch(userId -> userId != null && managedByCaller(userId));
    }

    /** The customer account within the caller's organization and franchises, or {@link CustomerNotFoundException}. */
    public User requireUser(String tenantId, String userId) {
        User user = users.findById(userId).orElseThrow(CustomerNotFoundException::new);
        if (!Objects.equals(blankToNull(user.getTenantId()), blankToNull(tenantId)) || !allowsFranchise(user.getFranchiseId())
                || !managedByCaller(user.getId())) {
            throw new CustomerNotFoundException();
        }
        return user;
    }

    /**
     * The customer behind the profile within the organization, whatever franchise they are in. Used for the other side of a
     * proposal: that customer's own agent mediates their side, so the caller needs no access to them, only to find them.
     */
    public Customer lookupInTenant(String tenantId, String profileId) {
        Profile profile = profiles.findById(profileId).orElseThrow(CustomerNotFoundException::new);
        User user = users.findById(profile.getUserId()).orElseThrow(CustomerNotFoundException::new);
        if (!Objects.equals(blankToNull(user.getTenantId()), blankToNull(tenantId))) {
            throw new CustomerNotFoundException();
        }
        return new Customer(profile, user);
    }

    /** True when the caller is in no franchise, or {@code franchiseA} or {@code franchiseB} is one of theirs. */
    public boolean allowsAnyFranchise(String franchiseA, String franchiseB) {
        List<String> mine = visibility.callerFranchises();
        if (mine.isEmpty()) {
            return true;
        }
        return (franchiseA != null && mine.contains(franchiseA)) || (franchiseB != null && mine.contains(franchiseB));
    }

    /** True when the caller is in no franchise, or {@code franchiseId} is one of theirs. */
    public boolean allowsFranchise(String franchiseId) {
        List<String> mine = visibility.callerFranchises();
        return mine.isEmpty() || (franchiseId != null && mine.contains(franchiseId));
    }

    /** The franchises the caller is limited to; empty when the caller may see every franchise of the organization. */
    public List<String> callerFranchises() {
        return visibility.callerFranchises();
    }

    private static String blankToNull(String value) {
        return value == null || value.isBlank() ? null : value;
    }
}
