package com.rider.locationservice.shared;

import java.time.Duration;
import java.util.List;

/**
 * Fixed values shared by more than one feature of this service: wire header names, the common API base path,
 * outbound client names and the standard error messages of the response envelope.
 */
public final class LocationCommonConstants {

    /** Shared service-to-service credential header (inbound check and outbound calls). */
    public static final String SERVICE_TOKEN_HEADER = "X-Rider-Service-Token";
    /** Correlation id header read from and echoed on every request. */
    public static final String CORRELATION_ID_HEADER = "X-Correlation-Id";
    /** MDC key holding the correlation id for the duration of a request. */
    public static final String CORRELATION_ID_MDC_KEY = "correlationId";
    /** The {@code Authorization} header, also exposed to browsers through CORS. */
    public static final String AUTHORIZATION_HEADER = "Authorization";

    /** Common base path of the Rider service APIs. */
    public static final String API_V1_PATH = "/api/v1";

    /** Resilient-caller names of the downstream services. */
    public static final String DISPATCH_SERVICE_NAME = "dispatch-service";
    public static final String CONFIG_SERVICE_NAME = "config-service";
    /** Resilient-caller name of the city (service-area) lookup against the config service. */
    public static final String CONFIG_CITIES_NAME = "config-service-cities";
    /** Config service API path, appended to the configured config service URL, and its call timeout. */
    public static final String CONFIG_API_PATH = "/api/v1/config";
    public static final Duration CONFIG_CALL_TIMEOUT = Duration.ofSeconds(2);

    /** ShedLock namespace of this service's lease locks in Redis. */
    public static final String LOCK_NAMESPACE = "rider-location";

    /** HTTP methods allowed through CORS. */
    public static final List<String> CORS_ALLOWED_METHODS = List.of("GET", "POST", "PUT", "PATCH", "DELETE", "OPTIONS");
    /** CORS wildcard (any header) and the path pattern the CORS rules apply to. */
    public static final String CORS_ANY = "*";
    public static final String CORS_ALL_PATHS = "/**";

    /** Standard error messages of the response envelope. */
    public static final String MSG_AUTHENTICATION_REQUIRED = "Authentication required. Please login.";
    public static final String MSG_ACCESS_DENIED = "Access denied. You do not have permission for this action.";
    public static final String MSG_MALFORMED_BODY = "Request body is missing or malformed.";
    public static final String MSG_UNEXPECTED_ERROR = "An unexpected error occurred. Please try again.";

    private LocationCommonConstants() {
    }
}
