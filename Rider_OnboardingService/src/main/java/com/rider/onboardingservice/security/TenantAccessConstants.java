package com.rider.onboardingservice.security;

/** Fixed names used to carry the caller's organization through a request. */
public final class TenantAccessConstants {

    /** JWT claim holding the organization of the session. */
    public static final String TENANT_CLAIM = "tenantId";
    /** Header a backend service caller may use to act for an organization; honoured only after the service-token check. */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    /** Request attribute set by {@link JwtAuthFilter} (service callers on the internal path). */
    public static final String AUTH_PRINCIPAL_ATTRIBUTE = "authPrincipal";
    /** Request attribute set by {@link AdminJwtAuthFilter} (admin console callers). */
    public static final String ADMIN_PRINCIPAL_ATTRIBUTE = "adminPrincipal";
    /** Role claim of the backend service identity. */
    public static final String SERVICE_ROLE = "SERVICE";
    /**
     * Id of the default organization. Records stored before organizations existed (no {@code tenantId}) belong to it, so
     * only it (and callers with no organization or no limit) may see them; every other organization never does.
     */
    public static final String DEFAULT_TENANT_ID = "default";

    private TenantAccessConstants() {
    }
}
