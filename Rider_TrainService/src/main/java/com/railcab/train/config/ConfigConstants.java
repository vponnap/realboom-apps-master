package com.railcab.train.config;

import java.time.Duration;

/** Fixed values of the service wiring: correlation id header and MDC key, and the config service client. */
public final class ConfigConstants {

    private ConfigConstants() {
    }

    public static final String CORRELATION_HEADER = "X-Correlation-ID";
    public static final String CORRELATION_MDC_KEY = "correlationId";

    /** Config service API path, appended to the configured config service URL. */
    public static final String CONFIG_API_PATH = "/api/v1/config";
    /** Resilient-caller name of the config service client. */
    public static final String CONFIG_CALLER_NAME = "config-service";
    public static final Duration CONFIG_CALL_TIMEOUT = Duration.ofSeconds(2);
}
