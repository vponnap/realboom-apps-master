package com.rider.rideservice.config;

import java.time.Duration;

/** Fixed values of the service wiring: WebSocket endpoints and the config service client. */
public final class ConfigConstants {

    /** Native STOMP endpoint for mobile clients. */
    public static final String WS_ENDPOINT = "/api/v1/ride/ws";
    /** SockJS fallback endpoint for browser tooling. */
    public static final String WS_SOCKJS_ENDPOINT = "/api/v1/ride/ws-sockjs";
    public static final String ALLOWED_ORIGIN_PATTERN = "*";
    /** STOMP session attribute holding the token expiry, checked on every SUBSCRIBE. */
    public static final String SESSION_TOKEN_EXPIRES_AT = "tokenExpiresAt";

    /** Config service API path, appended to the configured config service URL. */
    public static final String CONFIG_API_PATH = "/api/v1/config";
    /** Resilient-caller name of the config service client. */
    public static final String CONFIG_CALLER_NAME = "config-service";
    /** Resilient-caller name of the city (service-area) lookup against the config service. */
    public static final String CITY_CALLER_NAME = "config-service-cities";
    public static final Duration CONFIG_CALL_TIMEOUT = Duration.ofSeconds(2);

    private ConfigConstants() {
    }
}
