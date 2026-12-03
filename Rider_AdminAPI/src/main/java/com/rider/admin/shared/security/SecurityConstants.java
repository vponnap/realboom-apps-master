package com.rider.admin.shared.security;

/** Fixed names used by the security filters and by outbound calls that carry a token. */
public final class SecurityConstants {

    private SecurityConstants() {
    }

    /** Prefix of a bearer Authorization header value. */
    public static final String BEARER_PREFIX = "Bearer ";
    /** Prefix Spring Security puts in front of role authorities. */
    public static final String ROLE_PREFIX = "ROLE_";
    /** JWT claim holding the session's organization. */
    public static final String TENANT_CLAIM = "tenantId";
    /** JWT claim holding a single role. */
    public static final String ROLE_CLAIM = "role";
    /** JWT claim holding a list of roles. */
    public static final String ROLES_CLAIM = "roles";
    /** JWT claim holding the user's display name. */
    public static final String FULL_NAME_CLAIM = "fullName";
    /** Header carrying the shared service-to-service token. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Header carrying the gateway forward key. */
    public static final String GATEWAY_TOKEN_HEADER = "X-Gateway-Token";
    /** Proxy header listing the client address first. */
    public static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";

    /** Prefix of the server-to-server endpoints guarded by {@link InternalJwtAuthFilter}. */
    public static final String INTERNAL_PREFIX = "/api/internal";
    public static final String INTERNAL_PATTERN = INTERNAL_PREFIX + "/**";
    /** Public vendor self-registration. */
    public static final String VENDOR_REGISTER_PATH = "/api/v1/admin/vendors/register";
    /** Payment-gateway webhooks (signed, no user JWT). */
    public static final String WEBHOOKS_PATTERN = "/api/v1/admin/webhooks/**";
    /** Payment endpoints called by customer/driver apps without an admin JWT. */
    public static final String PAYMENT_PATTERN = "/api/v1/payment/**";
    public static final String ACTUATOR_HEALTH_PATH = "/actuator/health";
    public static final String ALL_PATHS_PATTERN = "/**";
    /** API documentation paths, open to everyone. */
    public static final String[] DOC_PATTERNS = {"/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**",
            "/javadoc", "/javadoc/**"};
}
