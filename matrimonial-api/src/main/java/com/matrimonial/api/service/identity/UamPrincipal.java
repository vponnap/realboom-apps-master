package com.matrimonial.api.service.identity;

import java.time.Instant;
import java.util.List;

/**
 * A caller whose access token was issued by Rider_UAM: id, the matrimony roles their UAM roles map to, issue time, email,
 * the organization the session is for (the token's tenantId claim; null when it has none) and the franchises the person owns or
 * works for (the token's franchiseIds claim; empty when they are in none).
 */
public record UamPrincipal(String userId, List<String> roles, Instant issuedAt, String email, String tenantId, List<String> franchiseIds,
                           List<String> ownedFranchiseIds, List<String> agentFranchiseIds) {

    public UamPrincipal {
        franchiseIds = franchiseIds == null ? List.of() : List.copyOf(franchiseIds);
        ownedFranchiseIds = ownedFranchiseIds == null ? List.of() : List.copyOf(ownedFranchiseIds);
        agentFranchiseIds = agentFranchiseIds == null ? List.of() : List.copyOf(agentFranchiseIds);
    }

    /** A caller whose token does not say whether they own or only work in their franchises (not limited to their own customers). */
    public UamPrincipal(String userId, List<String> roles, Instant issuedAt, String email, String tenantId, List<String> franchiseIds) {
        this(userId, roles, issuedAt, email, tenantId, franchiseIds, List.of(), List.of());
    }

    /** A caller in no franchise. */
    public UamPrincipal(String userId, List<String> roles, Instant issuedAt, String email, String tenantId) {
        this(userId, roles, issuedAt, email, tenantId, List.of(), List.of(), List.of());
    }

    /**
     * True for a person who only works as an agent in franchises and owns none: they are limited to the customers they manage. A token
     * that carries no agent claim (issued before it existed) is not agent-only, so an owner is never narrowed by an older token.
     */
    public boolean agentOnly() {
        return !agentFranchiseIds.isEmpty() && ownedFranchiseIds.isEmpty();
    }
}
