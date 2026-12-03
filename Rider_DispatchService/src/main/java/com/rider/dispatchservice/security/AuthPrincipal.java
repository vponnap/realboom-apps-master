package com.rider.dispatchservice.security;

public record AuthPrincipal(String userId, String role, String tenantId) {

    /** The backend service identity (service token), which acts on any user's data. */
    public static final String SERVICE_ROLE = SecurityConstants.ROLE_SERVICE;

    /** A caller whose session carries no organization. */
    public AuthPrincipal(String userId, String role) {
        this(userId, role, null);
    }

    public boolean isDriver() {
        return SecurityConstants.ROLE_DRIVER.equals(role);
    }

    public boolean isCustomer() {
        return SecurityConstants.ROLE_CUSTOMER.equals(role);
    }
}
