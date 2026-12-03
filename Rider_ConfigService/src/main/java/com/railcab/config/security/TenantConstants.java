package com.railcab.config.security;

/** Fixed names used by the security filters: the caller's organization, service credentials and bearer tokens. */
public final class TenantConstants {

    /** Header the admin API forwards; honoured only on service-credential calls. */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    /** JWT claim holding the session's organization. */
    public static final String TENANT_CLAIM = "tenantId";
    /** Name recorded for the backend service caller. */
    public static final String SERVICE_NAME = "internal-service";
    /** Header carrying the shared service-to-service token. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Prefix of a bearer Authorization header value. */
    public static final String BEARER_PREFIX = "Bearer ";
    /** Prefix Spring Security puts in front of role authorities. */
    public static final String ROLE_PREFIX = "ROLE_";
    /** Role carried by the tokens services mint for each other (see Rider_WorkflowService). */
    public static final String SERVICE_ROLE = "SERVICE";
    /** JWT claim holding a list of roles. */
    public static final String ROLES_CLAIM = "roles";
    /** JWT claim holding a single role. */
    public static final String ROLE_CLAIM = "role";
    /** Principal name Spring Security gives an unauthenticated caller. */
    public static final String ANONYMOUS_PRINCIPAL = "anonymousUser";
    public static final String AUTH_REQUIRED_MESSAGE = "Authentication required";
    public static final String UNAUTHENTICATED_CODE = "UNAUTHENTICATED";
    /** Counter of rejected user JWTs, tagged with {@link #METRIC_REASON_TAG}. */
    public static final String JWT_FAILURE_METRIC = "config_jwt_validation_failures_total";
    public static final String METRIC_REASON_TAG = "reason";
    /** Reason recorded when a service token is presented on a user API. */
    public static final String SERVICE_TOKEN_ON_USER_API = "ServiceTokenOnUserApi";
    /** Paths served by the internal (service credential) security chain. */
    public static final String INTERNAL_PATTERN = "/api/v1/config/internal/**";
    public static final String ACTUATOR_PATTERN = "/api/v1/config/actuator/**";
    public static final String ROOT_ACTUATOR_PATTERN = "/actuator/**";
    /** Public read-only content, open to anonymous GETs. */
    public static final String PUBLIC_PATTERN = "/api/v1/config/public/**";
    /** API documentation paths, open to everyone. */
    public static final String[] DOC_PATTERNS = {"/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**",
            "/javadoc", "/javadoc/**"};

    private TenantConstants() {
    }
}
