package com.railcab.train.security;

/** Fixed values of request authentication: token scheme, JWT claims, open paths and the unauthenticated answer. */
public final class SecurityConstants {

    private SecurityConstants() {
    }

    public static final String BEARER_PREFIX = "Bearer ";
    /** Spring authority prefix added to a role claim that does not carry it. */
    public static final String ROLE_PREFIX = "ROLE_";
    public static final String ROLES_CLAIM = "roles";
    public static final String ROLE_CLAIM = "role";
    /** Principal name Spring gives an anonymous request. */
    public static final String ANONYMOUS_USER = "anonymousUser";

    public static final String JWT_FAILURE_METRIC = "train_jwt_validation_failures_total";
    public static final String METRIC_REASON_TAG = "reason";

    public static final String UNAUTHENTICATED_CODE = "UNAUTHENTICATED";
    public static final String UNAUTHENTICATED_MESSAGE = "Authentication required";

    // ---- paths open without a token ----
    public static final String ACTUATOR_PATTERN = "/api/v1/train/actuator/**";
    public static final String ROOT_ACTUATOR_PATTERN = "/actuator/**";
    public static final String[] DOC_PATTERNS = {"/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**",
            "/javadoc", "/javadoc/**"};
    public static final String PUBLIC_PATTERN = "/api/v1/train/public/**";
    /** Open for GET only. */
    public static final String SEARCH_PATTERN = "/api/v1/train/search/**";
}
