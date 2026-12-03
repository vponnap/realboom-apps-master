package com.rider.locationservice.security;

/** Fixed names used to carry the caller's organization. */
public final class TenantConstants {

    /** Header the admin API forwards; honoured only on service-token calls. */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    /** JWT claim holding the session's organization. */
    public static final String TENANT_CLAIM = "tenantId";
    /** Role of the backend service caller. */
    public static final String SERVICE_ROLE = "SERVICE";

    private TenantConstants() {
    }
}
