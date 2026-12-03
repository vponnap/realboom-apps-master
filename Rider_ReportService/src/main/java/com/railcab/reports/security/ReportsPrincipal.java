package com.railcab.reports.security;

import java.security.Principal;
import java.util.List;

import org.springframework.util.StringUtils;

/**
 * The caller as the gateway vouched for them (see {@link GatewayAuthFilter}).
 *
 * <p>The principal is also the WebSocket user: {@link #getName()} is the user id, so a notification sent to a user id
 * reaches exactly that user's STOMP session.
 *
 * @param userId   id of the signed-in user ({@code X-User-Id})
 * @param role     primary role ({@code X-User-Role}), or null
 * @param roles    every role of the user ({@code X-User-Roles}); never null
 * @param tenantId the organization of the session ({@code X-Tenant-Id}), or null when the token carries none
 * @param elevated true when the gateway flagged the caller as holding the platform elevated-access privilege
 *                 ({@code X-User-Elevated}); this replaces the original service's checks of admin role names
 */
public record ReportsPrincipal(String userId, String role, List<String> roles, String tenantId, boolean elevated)
        implements Principal {

    public ReportsPrincipal {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }

    /** The user id: Spring Security and STOMP use it as the principal name. */
    @Override
    public String getName() {
        return userId;
    }

    public boolean hasTenant() {
        return StringUtils.hasText(tenantId);
    }
}
