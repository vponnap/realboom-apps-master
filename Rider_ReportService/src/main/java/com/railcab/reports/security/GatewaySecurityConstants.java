package com.railcab.reports.security;

/**
 * Wire-level constants of the gateway trust model: the headers the API gateway sets on every forwarded request and the
 * path prefixes that are served without a gateway identity. Header names are shared with the gateway
 * ({@code GatewayConstants} in Rider_ApiGateway) and must not be renamed here alone.
 */
public final class GatewaySecurityConstants {

    /** Shared secret the gateway adds to every forwarded request; services trust the identity headers only with it. */
    public static final String GATEWAY_TOKEN_HEADER = "X-Gateway-Token";
    /** Id of the signed-in user (from the verified access token). */
    public static final String USER_ID_HEADER = "X-User-Id";
    /** Primary role of the signed-in user. */
    public static final String USER_ROLE_HEADER = "X-User-Role";
    /** Every role of the signed-in user, comma separated. */
    public static final String USER_ROLES_HEADER = "X-User-Roles";
    /** The organization of the caller's session (the token's tenantId claim), set by the gateway only. */
    public static final String TENANT_ID_HEADER = "X-Tenant-Id";
    /** "true" when one of the caller's roles holds the platform elevated-access privilege (replaces role-name checks). */
    public static final String USER_ELEVATED_HEADER = "X-User-Elevated";
    /** Delimiter of {@link #USER_ROLES_HEADER}. */
    public static final String ROLE_LIST_DELIMITER = ",";

    /** Base path of every API of this service (the gateway forwards in this backend form). */
    public static final String API_BASE_PATH = "/api/v1/reports";
    /** Actuator base path ({@code management.endpoints.web.base-path}); monitoring probes carry no gateway identity. */
    public static final String ACTUATOR_PATH_PREFIX = API_BASE_PATH + "/actuator";

    /**
     * Prefix of the service-to-service endpoints ({@code /api/v1/reports/internal/**}): authenticated by
     * {@link InternalServiceAuthFilter} with the shared service token, never by the gateway identity.
     */
    public static final String INTERNAL_PATH_PREFIX = API_BASE_PATH + "/internal";
    /** Ant pattern of {@link #INTERNAL_PATH_PREFIX} for the security chain. */
    public static final String INTERNAL_PATH_PATTERN = INTERNAL_PATH_PREFIX + "/**";
    /** Shared service-to-service credential header (the platform's {@code rider.internal.service-token}). */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Optional header naming the calling service (recorded as the principal's user id {@code SERVICE:<name>}). */
    public static final String SERVICE_NAME_HEADER = "X-Rider-Service-Name";
    /** Authority granted to a caller holding the service token; required on the internal paths only. */
    public static final String SERVICE_AUTHORITY = "ROLE_SERVICE";
    /** Role recorded on the principal of an internal caller. */
    public static final String SERVICE_ROLE = "SERVICE";
    /** Prefix of the principal's user id for an internal caller. */
    public static final String SERVICE_PRINCIPAL_PREFIX = "SERVICE:";
    /** Service name used when the caller does not name itself. */
    public static final String DEFAULT_SERVICE_NAME = "internal";
    /** Characters NOT allowed in a service name (they are dropped). */
    public static final String SERVICE_NAME_STRIP = "[^A-Za-z0-9._-]";
    /** Longest service name kept. */
    public static final int MAX_SERVICE_NAME_LENGTH = 40;

    /** Response body when the gateway token or the user id is missing or wrong. */
    public static final String UNAUTHORIZED_BODY = "{\"success\":false,\"message\":\"Unauthorized reports request\",\"data\":null}";
    /** Response body when the organization header is missing (message kept from the original TenantHeaderInterceptor). */
    public static final String TENANT_REQUIRED_BODY = "{\"success\":false,\"message\":\"X-Tenant-Id header is required.\"}";

    private GatewaySecurityConstants() {
    }
}
