package com.rider.workflowservice.security;

/** Fixed values of the organization (tenant) separation rules. */
public final class TenantAccessConstants {

    /**
     * Header a backend service may use to act inside one organization. It is honoured only after the bearer token has
     * been verified and carries the {@link AuthPrincipal#SERVICE_ROLE} role; for anyone else it is ignored.
     */
    public static final String TENANT_HEADER = "X-Tenant-Id";

    /** Request attribute holding the caller's {@link AuthPrincipal}, set by {@link JwtAuthFilter}. */
    public static final String PRINCIPAL_ATTRIBUTE = "authPrincipal";

    private TenantAccessConstants() {
    }
}
