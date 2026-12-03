package com.railcab.config.security;

import java.security.Principal;

/**
 * The authenticated caller. Implements {@link Principal} so the security context's name stays the user id
 * ({@link CurrentUser#requireId()}).
 *
 * @param userId   the UAM user id (token subject), or {@code internal-service} for the backend service caller
 * @param tenantId the organization of the caller's session (the JWT's {@code tenantId} claim; for the backend service
 *                 caller, the {@code X-Tenant-Id} header honoured only after the service credential was verified); null when none
 * @param service  true for the backend service caller
 */
public record AuthPrincipal(String userId, String tenantId, boolean service) implements Principal {

    @Override
    public String getName() {
        return userId;
    }
}
