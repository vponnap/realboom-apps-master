package com.railcab.train.security;

/** Fixed names used to carry the caller's organization. */
public final class TenantConstants {

    /** JWT claim holding the session's organization. */
    public static final String TENANT_CLAIM = "tenantId";
    /** Authority of a backend service token. */
    public static final String SERVICE_AUTHORITY = "ROLE_SERVICE";

    private TenantConstants() {
    }
}
