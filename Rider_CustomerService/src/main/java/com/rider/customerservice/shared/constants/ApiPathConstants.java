package com.rider.customerservice.shared.constants;

/** Base paths of this service's HTTP API, shared by more than one feature. */
public final class ApiPathConstants {

    private ApiPathConstants() {
    }

    /** Root of the gateway-reachable customer API. */
    public static final String CUSTOMER_API_BASE = "/api/v1/customer";
    /** Root of the service-token-only internal API (never routed by the gateway). */
    public static final String INTERNAL_API_BASE = "/api/v1/internal";
}
