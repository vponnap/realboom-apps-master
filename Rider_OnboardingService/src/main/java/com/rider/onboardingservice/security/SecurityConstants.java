package com.rider.onboardingservice.security;

/** Fixed paths and messages of this service's request authentication filters. */
public final class SecurityConstants {

    /** Path prefix of the service-identity protected internal endpoints. */
    public static final String INTERNAL_PATH_PREFIX = "/api/v1/internal";
    /** Path prefix of the admin-console endpoints. */
    public static final String ADMIN_PATH_PREFIX = "/api/v1/onboarding/admin";

    /** Rejection messages. */
    public static final String MSG_AUTHENTICATION_REQUIRED = "Authentication required. Please login.";
    public static final String MSG_INVALID_TOKEN = "Invalid or expired authentication token.";
    public static final String MSG_ACCESS_DENIED = "Access denied.";
    public static final String MSG_ADMIN_AUTHENTICATION_REQUIRED = "Admin authentication required. Please login.";
    public static final String MSG_INVALID_ADMIN_TOKEN = "Invalid or expired admin authentication token.";

    private SecurityConstants() {
    }
}
