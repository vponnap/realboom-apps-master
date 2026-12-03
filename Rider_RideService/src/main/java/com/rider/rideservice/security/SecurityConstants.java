package com.rider.rideservice.security;

/** Fixed values of request authentication: headers, token scheme, the service identity and the open/service-only paths. */
public final class SecurityConstants {

    /** Private service-to-service credential header. */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** The organization a backend service acts for, when acting for a user's session; honoured only with a valid service token. */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    public static final String BEARER_PREFIX = "Bearer ";
    public static final String ROLE_PREFIX = "ROLE_";
    public static final String ROLE_CLAIM = "role";
    public static final String TENANT_CLAIM = "tenantId";

    /** The backend service identity (service token), which acts on any user's data. */
    public static final String SERVICE_ROLE = "SERVICE";
    /** Principal id of a request authenticated by the service token. */
    public static final String SERVICE_PRINCIPAL = "internal-service";
    public static final String SERVICE_AUTHORITY = ROLE_PREFIX + SERVICE_ROLE;

    // ---- paths ----
    /** Backend-only endpoints, served by the service-token chain. */
    public static final String[] SERVICE_ONLY_PATTERNS = {"/api/v1/ride/rides/*/assign-driver",
            "/api/v1/ride/rides/*/payment-result", "/api/v1/internal/**"};
    public static final String[] DOC_PATTERNS = {"/v3/api-docs", "/v3/api-docs/**", "/swagger-ui.html", "/swagger-ui/**",
            "/javadoc", "/javadoc/**"};
    public static final String[] HEALTH_PATTERNS = {"/actuator/health", "/actuator/info"};
    /** STOMP handshake paths; the identity is checked in the CONNECT interceptor. */
    public static final String[] WS_PATTERNS = {"/api/v1/ride/ws", "/api/v1/ride/ws/**", "/api/v1/ride/ws-sockjs/**"};
    /** Raw call-signaling socket; the identity is checked in the handler. */
    public static final String WS_SIGNAL_PATTERN = "/api/v1/ride/ws-signal/**";
    /** Public trip-tracking read by share token (X-Share-Token); open for GET only, every other method needs a login. */
    public static final String PUBLIC_TRACK_PATH = "/api/v1/ride/public/track";

    private SecurityConstants() {
    }
}
