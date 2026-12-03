package com.rider.workflowservice.security;

import com.rider.workflowservice.common.CommonConstants;
import java.util.List;

/**
 * Ported from Rider_PricingService's security.AuthPrincipal — attached to the request as an
 * attribute by JwtAuthFilter. {@code role} is the token's single "role" claim; {@code roles} is the
 * full list (UAM puts only the first role in "role", so checks for a specific role use the list).
 */
public record AuthPrincipal(String userId, String role, List<String> roles, String username, boolean elevated, String tenantId) {

    /** A caller without an organization (a service, or a test). */
    public AuthPrincipal(String userId, String role, List<String> roles, String username, boolean elevated) {
        this(userId, role, roles, username, elevated, null);
    }

    public AuthPrincipal(String userId, String role, List<String> roles, String username) {
        this(userId, role, roles, username, false);
    }

    public AuthPrincipal(String userId, String role, List<String> roles) {
        this(userId, role, roles, null, false);
    }

    /** A caller the gateway vouched for as holding the elevated-access privilege (see {@link GatewayElevation}). */
    public static AuthPrincipal elevated(String userId, String role, List<String> roles) {
        return new AuthPrincipal(userId, role, roles, null, true);
    }

    public static final String SERVICE_ROLE = CommonConstants.SERVICE_ROLE;
    private static final List<String> END_USER_ROLES = List.of(CommonConstants.CUSTOMER_ROLE, CommonConstants.DRIVER_ROLE, CommonConstants.VENDOR_ROLE);

    public AuthPrincipal {
        roles = roles == null ? List.of() : List.copyOf(roles);
    }

    /** A backend service (for example Onboarding) acting on its own behalf, not a signed-in person. */
    public boolean isService() {
        return SERVICE_ROLE.equals(role);
    }

    /** Every role the caller holds: the single "role" claim plus the full list. */
    public List<String> allRoles() {
        if (role == null || role.isBlank() || roles.contains(role)) {
            return roles;
        }
        return java.util.stream.Stream.concat(java.util.stream.Stream.of(role), roles.stream()).toList();
    }

    /**
     * An applicant-side account (a customer, driver or vendor using the mobile apps). Workflow is a back-office
     * tool: the gateway only checks privileges on paths it has a rule for, so this service refuses these
     * callers itself rather than rely on every new path having a rule.
     */
    public boolean isEndUser() {
        return !isService() && allRoles().stream().anyMatch(END_USER_ROLES::contains);
    }

    /** The same caller, also holding {@code tokens} (for example the departments they belong to), for assignment checks. */
    public AuthPrincipal withExtraRoles(List<String> tokens) {
        if (tokens == null || tokens.isEmpty()) {
            return this;
        }
        return new AuthPrincipal(userId, role,
                java.util.stream.Stream.concat(roles.stream(), tokens.stream()).distinct().toList(), username, elevated, tenantId);
    }

    /** True when the gateway marked this caller as holding the elevated-access privilege (no role names involved). */
    public boolean isElevated() {
        return elevated;
    }
}
