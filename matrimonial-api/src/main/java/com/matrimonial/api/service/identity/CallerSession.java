package com.matrimonial.api.service.identity;

import java.util.List;

/**
 * What the request's authentication carries besides the user id: the organization of the session and the franchises the caller
 * belongs to. Set as the authentication's details by the JWT filter; read back with {@link CallerTenant} and {@link CallerFranchises}.
 */
public record CallerSession(String tenantId, List<String> franchiseIds, boolean agentOnly) {

    public CallerSession {
        franchiseIds = franchiseIds == null ? List.of() : List.copyOf(franchiseIds);
    }

    /** A session that is not limited to the caller's own customers. */
    public CallerSession(String tenantId, List<String> franchiseIds) {
        this(tenantId, franchiseIds, false);
    }
}
