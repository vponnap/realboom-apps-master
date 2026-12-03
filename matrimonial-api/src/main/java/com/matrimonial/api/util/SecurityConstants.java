package com.matrimonial.api.util;

/**
 * Security wire values shared by the inbound filters (config) and the services that read or send credentials. Kept here,
 * not in {@code config}, so services can use them without importing the wiring layer.
 */
public final class SecurityConstants {

    /** Scheme prefix of an {@code Authorization} header carrying a JWT. */
    public static final String BEARER_PREFIX = "Bearer ";

    /** Spring Security's prefix for an authority made from a role name. */
    public static final String ROLE_PREFIX = "ROLE_";

    /** Authority of a caller authenticated with the shared service credential or a service JWT. */
    public static final String SERVICE_AUTHORITY = ROLE_PREFIX + "SERVICE";

    private SecurityConstants() {
    }
}
