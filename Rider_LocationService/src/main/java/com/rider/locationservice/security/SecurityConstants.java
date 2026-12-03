package com.rider.locationservice.security;

/** Fixed names and messages of this service's request authentication. */
public final class SecurityConstants {

    /** Path prefix of the service-token protected internal endpoints. */
    public static final String INTERNAL_PATH_PREFIX = "/api/v1/internal";
    /** Scheme prefix of a bearer {@code Authorization} header. */
    public static final String BEARER_PREFIX = "Bearer ";
    /** Prefix Spring Security expects on role authorities. */
    public static final String ROLE_AUTHORITY_PREFIX = "ROLE_";
    /** Authority granted to a verified backend service caller. */
    public static final String SERVICE_AUTHORITY = ROLE_AUTHORITY_PREFIX + TenantConstants.SERVICE_ROLE;
    /** User id recorded for a verified backend service caller. */
    public static final String INTERNAL_SERVICE_USER_ID = "internal-service";
    /** JWT claim holding the caller's role. */
    public static final String ROLE_CLAIM = "role";

    /** End-user roles carried in the JWT. */
    public static final String ROLE_CUSTOMER = "CUSTOMER";
    public static final String ROLE_DRIVER = "DRIVER";

    /** Minimum length of the HS256 signing secret. */
    public static final int MIN_JWT_SECRET_LENGTH = 32;

    /** Error returned when the service token is missing or wrong. */
    public static final String MSG_INVALID_SERVICE_TOKEN = "Invalid or missing service token.";

    private SecurityConstants() {
    }
}
