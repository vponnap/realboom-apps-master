package com.rider.customerservice.shared.constants;

/**
 * HTTP header names exchanged with sibling services and the gateway. Shared by the inbound
 * security filters and the outbound clients, so the two sides can never drift apart.
 */
public final class HttpHeaderConstants {

    private HttpHeaderConstants() {
    }

    /** Service-to-service shared secret header (checked by every Rider service's internal API). */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** The organization a backend service acts for; only honoured together with a valid service token. */
    public static final String TENANT_HEADER = "X-Tenant-Id";
    /** Gateway-forward key Rider_DMS checks on calls that did not come through the gateway. */
    public static final String GATEWAY_TOKEN_HEADER = "X-Gateway-Token";
    /** Identity headers Rider_DMS reads to attribute an upload or lookup to a user. */
    public static final String USER_ID_HEADER = "X-User-Id";
    public static final String USER_ROLE_HEADER = "X-User-Role";
    /** Scheme prefix of an {@code Authorization} header carrying a JWT. */
    public static final String BEARER_PREFIX = "Bearer ";
}
