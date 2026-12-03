package com.railcab.uam.auth;

/**
 * Fixed values of the sign-in feature: request headers, refresh-token shape, audit entity type and the
 * messages shown when a sign-in is refused.
 */
public final class AuthConstants {

    /** Account types that carry staff access: never created through the public register endpoint. */
    public static final java.util.Set<com.railcab.uam.enums.UamEnums.UserType> STAFF_USER_TYPES = java.util.EnumSet.of(
            com.railcab.uam.enums.UamEnums.UserType.SUPER_ADMIN, com.railcab.uam.enums.UamEnums.UserType.ADMIN,
            com.railcab.uam.enums.UamEnums.UserType.OPS, com.railcab.uam.enums.UamEnums.UserType.SECURITY);

    /** Optional request header naming the registered application the caller is signing in to. */
    public static final String APPLICATION_CODE_HEADER = "X-Application-Code";

    /** Proxy header listing the client address followed by each proxy hop. */
    public static final String FORWARDED_FOR_HEADER = "X-Forwarded-For";

    /** Proxy header carrying the client address seen by the front proxy. */
    public static final String REAL_IP_HEADER = "X-Real-IP";

    /** Value some proxies put in a forwarding header when they do not know the address. */
    public static final String UNKNOWN_ADDRESS = "unknown";

    /** Longest textual IP literal (a full IPv6 address with an embedded IPv4 part). */
    public static final int MAX_IP_LITERAL_LENGTH = 45;

    /** Client type recorded on refresh tokens issued at sign-in. */
    public static final String REFRESH_TOKEN_CLIENT_TYPE = "web";

    /** Random bytes in a refresh token before encoding. */
    public static final int REFRESH_TOKEN_BYTES = 32;

    /** Audit entity type of a sign-in session. */
    public static final String AUTH_SESSION_ENTITY = "AUTH_SESSION";

    /** Shown when the account is locked out after too many failed attempts. */
    public static final String LOGIN_LOCKED_MESSAGE = "Too many failed login attempts. Please try again later.";

    /** Shown when the authenticator (TOTP) code is wrong. */
    public static final String INVALID_AUTHENTICATOR_CODE_MESSAGE = "Invalid authenticator code";

    /** Shown when the user name or password is wrong (deliberately not saying which). */
    public static final String INVALID_CREDENTIALS_MESSAGE = "Invalid username or password";

    /** Google sign-in by an application that names itself, for an email that has no account (nothing is created for it). */
    public static final String GOOGLE_ACCOUNT_NOT_REGISTERED_MESSAGE =
            "No account found for this Google email. Please register first.";

    /**
     * Error code (403) of a sign-in or refresh refused because the account's only access to the application came from franchise
     * roles and none of its franchises is ACTIVE (closed, suspended, pending or none). Clients map it to their own translated text.
     */
    public static final String ERROR_FRANCHISE_INACTIVE = "FRANCHISE_INACTIVE";

    /** Shown with {@link #ERROR_FRANCHISE_INACTIVE}; English fallback for clients that do not map the code. */
    public static final String FRANCHISE_INACTIVE_MESSAGE =
            "Your franchise is not active, so you cannot sign in with your franchise role. Please contact your organization's administrator.";

    /** Reason recorded in the sign-in audit for {@link #ERROR_FRANCHISE_INACTIVE}. */
    public static final String FRANCHISE_INACTIVE_AUDIT_REASON = "No active franchise for the franchise role(s)";

    private AuthConstants() {
    }
}
