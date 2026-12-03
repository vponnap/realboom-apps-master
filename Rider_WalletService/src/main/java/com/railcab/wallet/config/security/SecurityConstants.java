package com.railcab.wallet.config.security;

/** Header names, claim names and paths of the security configuration. */
public final class SecurityConstants {

    private SecurityConstants() {
    }

    /** Shared service-to-service credential header. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Optional header naming the calling service (recorded as {@code SERVICE:<name>} on journals). */
    public static final String SERVICE_NAME_HEADER = "X-Rider-Service-Name";
    /** Organization a trusted service call acts for; read only after the service credential has been verified. */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    /** A valid organization id: letters, digits, dot, underscore, dash, at most 64 characters. */
    public static final String TENANT_ID_PATTERN = "[A-Za-z0-9._-]{1,64}";
    public static final String AUTHORIZATION_HEADER = "Authorization";
    public static final String BEARER_PREFIX = "Bearer ";
    public static final String ROLE_PREFIX = "ROLE_";
    /** Role carried by the tokens services mint for each other. */
    public static final String SERVICE_ROLE = "SERVICE";
    /** Prefix of the user id recorded for an internal caller. */
    public static final String SERVICE_PREFIX = "SERVICE:";
    /** Service name used when the caller does not name itself. */
    public static final String DEFAULT_SERVICE_NAME = "internal";
    /** Characters NOT allowed in a service name (they are dropped). */
    public static final String SERVICE_NAME_STRIP = "[^A-Za-z0-9._-]";
    public static final int MAX_SERVICE_NAME_LENGTH = 40;
    public static final String INTERNAL_PATTERN = "/api/v1/wallet/internal/**";
    /**
     * Internal endpoints that move money into a customer's wallet on behalf of a stored record (payment, refund, old
     * balance, franchise agent allocation, franchise commission, ride settlement). A service call to them must name its organization
     * (token claim or X-Tenant-Id): never the default (docs/FRANCHISE_PLAN.md step 7).
     */
    public static final java.util.List<String> TENANT_REQUIRED_INTERNAL_PATHS = java.util.List.of(
            "/api/v1/wallet/internal/purchases", "/api/v1/wallet/internal/opening-balances",
            "/api/v1/wallet/internal/refund-credits", "/api/v1/wallet/internal/franchise-agent-allocations",
            "/api/v1/wallet/internal/franchise-commissions", "/api/v1/wallet/internal/ride-settlements");
    /** Error code and message of a service call that named no organization where one is required (answered 400). */
    public static final String TENANT_REQUIRED_CODE = "TENANT_REQUIRED";
    public static final String TENANT_REQUIRED_MESSAGE =
            "This call must name its organization: a tenantId claim in the service token or the X-Tenant-Id header";
    /** Error code and message of a service call whose X-Tenant-Id header is malformed (answered 400). */
    public static final String TENANT_INVALID_CODE = "VALIDATION_ERROR";
    public static final String TENANT_INVALID_MESSAGE = "X-Tenant-Id is not a valid organization id";
    /** The error envelope the filter writes (CommonResponseObject): message, error code, timestamp. */
    public static final String ERROR_BODY_TEMPLATE =
            "{\"success\":false,\"message\":\"%s\",\"responseObject\":null,\"errorCode\":\"%s\",\"timestamp\":\"%s\"}";
    public static final String JSON_CONTENT_TYPE = "application/json";
    /**
     * Internal paths under which every call must name its organization (token claim or X-Tenant-Id): the partner float
     * postings and reads, which move or expose a holder's money. A prefix, matched on path segments.
     */
    public static final java.util.List<String> TENANT_REQUIRED_INTERNAL_PREFIXES = java.util.List.of(
            "/api/v1/wallet/internal/partner-floats", "/api/v1/wallet/internal/drivers", "/api/v1/wallet/internal/sales",
            "/api/v1/wallet/internal/earnings");
    public static final String ACTUATOR_PATTERN = "/api/v1/wallet/actuator/**";
    public static final String ROOT_ACTUATOR_PATTERN = "/actuator/**";
    public static final String UNAUTHENTICATED_CODE = "UNAUTHENTICATED";
    public static final String UNAUTHENTICATED_MESSAGE = "Authentication required";
    public static final int MIN_SECRET_BYTES = 32;
    public static final String ROLES_CLAIM = "roles";
    public static final String ROLE_CLAIM = "role";
    public static final String APPS_CLAIM = "apps";
    public static final String TENANT_CLAIM = "tenantId";
    /** The person's active franchises in the session's organization (set by UAM, asked of Rider_FranchiseService). */
    public static final String FRANCHISE_IDS_CLAIM = "franchiseIds";
    public static final String JWT_FAILURE_METRIC = "wallet_jwt_validation_failures_total";
    public static final String METRIC_REASON_TAG = "reason";
    public static final String SERVICE_TOKEN_ON_USER_API = "ServiceTokenOnUserApi";
    public static final String[] DOC_PATTERNS = {"/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html",
            "/swagger-ui/**", "/javadoc", "/javadoc/**"};
}
