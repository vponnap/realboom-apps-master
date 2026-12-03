package com.rider.driverearningsservice.security;

/**
 * The authenticated caller.
 *
 * @param userId   the JWT subject, or {@code internal-service}
 * @param role     the JWT role claim, or {@code SERVICE}
 * @param tenantId the organization of the caller's session (the JWT's {@code tenantId} claim; for the backend
 *                 {@code SERVICE} identity, the organization it forwards on behalf of a user, if any)
 */
public record AuthPrincipal(String userId, String role, String tenantId) {

    /** The backend service identity (service token), which acts on any user's data. */
    public static final String SERVICE_ROLE = SecurityConstants.ROLE_SERVICE;

    /** A caller whose session has no organization. */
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
