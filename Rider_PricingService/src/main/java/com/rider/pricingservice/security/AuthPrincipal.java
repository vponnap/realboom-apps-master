package com.rider.pricingservice.security;

/**
 * Ported from the monolith's security.AuthPrincipal — attached to the request as an attribute.
 *
 * @param tenantId the organization of the caller's session (the JWT's {@code tenantId} claim; for the backend service
 *                 caller, the {@code X-Tenant-Id} header honoured only after the service-token check); null when none
 */
public record AuthPrincipal(String userId, String role, String tenantId) {

    /** A caller with no organization. */
    public AuthPrincipal(String userId, String role) {
        this(userId, role, null);
    }

    public boolean isCustomer() {
        return TenantConstants.CUSTOMER_ROLE.equals(role);
    }

    public boolean isDriver() {
        return TenantConstants.DRIVER_ROLE.equals(role);
    }

    /** True for the backend service caller (valid service token). */
    public boolean isService() {
        return TenantConstants.SERVICE_ROLE.equals(role);
    }
}
