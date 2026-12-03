package com.railcab.wallet.config;

/** Header and MDC key of the correlation id. */
public final class CorrelationConstants {

    private CorrelationConstants() {
    }

    /** Header set by the API gateway and forwarded on every outbound call. */
    public static final String HEADER = "X-Correlation-ID";
    /** MDC key (also in the log pattern). */
    public static final String MDC_KEY = "correlationId";
    /** Longest correlation id accepted from a caller. */
    public static final int MAX_LENGTH = 100;
}
