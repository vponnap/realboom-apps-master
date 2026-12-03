package com.rider.dispatchservice.security;

/** Fixed values of the authentication and authorization layer. */
public final class SecurityConstants {

    private SecurityConstants() {
    }

    /** Role claim values of end users and of the backend service identity. */
    public static final String ROLE_CUSTOMER = "CUSTOMER";
    public static final String ROLE_DRIVER = "DRIVER";
    public static final String ROLE_SERVICE = "SERVICE";

    /** Spring Security authority prefix put in front of the role claim. */
    public static final String ROLE_AUTHORITY_PREFIX = "ROLE_";
    /** Authority granted to a caller presenting a valid service token. */
    public static final String SERVICE_AUTHORITY = ROLE_AUTHORITY_PREFIX + ROLE_SERVICE;
    /** User id of the principal built for a valid service token. */
    public static final String INTERNAL_SERVICE_USER_ID = "internal-service";

    /** Prefix and matcher pattern of the service-token-only internal API. */
    public static final String INTERNAL_PATH_PREFIX = "/api/v1/internal/";
    public static final String INTERNAL_API_PATTERN = INTERNAL_PATH_PREFIX + "**";
    /** Dispatch and driver API patterns (currently open; secured at the network layer). */
    public static final String DISPATCH_API_PATTERN = "/api/v1/dispatch/**";
    public static final String DISPATCH_DRIVERS_API_PATTERN = "/api/v1/dispatch/drivers/**";

    /** Minimum HS256 secret length, in characters. */
    public static final int MIN_JWT_SECRET_LENGTH = 32;
    /** Token lifetime used when {@code jwt.expiry-days} is missing or not positive. */
    public static final long DEFAULT_JWT_EXPIRY_DAYS = 30;
}
