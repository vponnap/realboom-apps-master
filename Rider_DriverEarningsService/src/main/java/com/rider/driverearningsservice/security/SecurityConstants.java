package com.rider.driverearningsservice.security;

/** Fixed values of the authentication and authorization layer. */
public final class SecurityConstants {

    private SecurityConstants() {
    }

    /** Role claim values of end users and of the backend service identity. */
    public static final String ROLE_CUSTOMER = "CUSTOMER";
    public static final String ROLE_DRIVER = "DRIVER";
    public static final String ROLE_SERVICE = "SERVICE";

    /** Scheme prefix of an {@code Authorization} header carrying a JWT. */
    public static final String BEARER_PREFIX = "Bearer ";
    /** Spring Security authority prefix put in front of the role claim. */
    public static final String ROLE_AUTHORITY_PREFIX = "ROLE_";

    /** Minimum HS256 secret length, in characters. */
    public static final int MIN_JWT_SECRET_LENGTH = 32;
    /** Token lifetime used when {@code jwt.expiry-days} is missing or not positive. */
    public static final long DEFAULT_JWT_EXPIRY_DAYS = 30;
}
