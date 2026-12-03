package com.matrimonial.api.config;

/**
 * The one place the public URL layout of this service is defined. Every controller builds its mapping from
 * {@link #BASE} (or {@link #INTERNAL_BASE} for service-to-service endpoints), and the security, rate-limit,
 * WebSocket and OAuth2 configuration reuse the same values, so moving the prefix is a one-line change.
 *
 * <p>The layout follows the Rider platform: {@code /api/v1/<service>/...} for end-user endpoints (the API gateway
 * forwards {@code /api/v1/matrimony/**} untouched) and {@code /api/v1/internal/<resource>} for calls from other
 * Rider services.
 */
public final class ApiPaths {

    /** Prefix of every end-user endpoint. */
    public static final String BASE = "/api/v1/matrimony";

    /** Everything under {@code /api}, including paths no controller maps (so they get the JSON 401, not a redirect). */
    public static final String API_PATTERN = "/api/**";

    /** Prefix of endpoints reachable only by another Rider service (shared service token). */
    public static final String INTERNAL_BASE = "/api/v1/internal";

    /** Every internal path, matched by the dedicated service-token security chain. */
    public static final String INTERNAL_PATTERN = INTERNAL_BASE + "/**";

    /** Public authentication endpoints (register, login, refresh, ...). */
    public static final String AUTH_PATTERN = BASE + "/auth/**";

    /** Register endpoint, rate limited per client address. */
    public static final String REGISTER = BASE + "/auth/register";

    /** Login endpoint, rate limited per client address. */
    public static final String LOGIN = BASE + "/auth/login";

    /** Self-registration switches the sign-in page reads before anyone has a token. Public. */
    public static final String SELF_REGISTRATION_CONFIG = BASE + "/config/self-registration";

    /** The reference lists (religion, country, state, city, ...) for the public sign-up form, which has no token yet. Public, GET only. */
    public static final String PUBLIC_CONFIG_OPTIONS = BASE + "/config/public-options";

    /** Plain WebSocket endpoint (SockJS). The handshake carries no JWT; STOMP CONNECT authenticates. */
    public static final String WS = BASE + "/ws";

    /** Raw WebSocket endpoint (native WebSocket clients such as the Flutter app). */
    public static final String WS_RAW = BASE + "/ws-raw";

    /** Both WebSocket endpoints and everything beneath them. */
    public static final String[] WS_PATTERNS = {WS + "/**", WS_RAW + "/**"};

    /** Where the OAuth2 login handshake starts: {@code <this>/google}. */
    public static final String OAUTH2_AUTHORIZATION_BASE = BASE + "/oauth2/authorization";

    /** Where the identity provider redirects back to: {@code <this>/google}. */
    public static final String OAUTH2_CALLBACK_BASE = BASE + "/login/oauth2/code";

    /** Matcher for {@link #OAUTH2_AUTHORIZATION_BASE} and {@link #OAUTH2_CALLBACK_BASE}. */
    public static final String[] OAUTH2_PATTERNS = {BASE + "/oauth2/**", BASE + "/login/oauth2/**"};

    private ApiPaths() {
    }
}
