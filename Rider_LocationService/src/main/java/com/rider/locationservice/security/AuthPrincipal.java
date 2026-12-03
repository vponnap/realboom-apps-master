package com.rider.locationservice.security;

/**
 * The authenticated caller.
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
        return SecurityConstants.ROLE_CUSTOMER.equals(role);
    }

    public boolean isDriver() {
        return SecurityConstants.ROLE_DRIVER.equals(role);
    }
}
