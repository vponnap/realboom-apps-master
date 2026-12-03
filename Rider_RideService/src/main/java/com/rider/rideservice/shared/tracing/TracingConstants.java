package com.rider.rideservice.shared.tracing;

/** Correlation id header and MDC key, shared by the inbound filter and outbound web clients. */
public final class TracingConstants {

    public static final String CORRELATION_HEADER = "X-Correlation-Id";
    public static final String CORRELATION_MDC_KEY = "correlationId";

    private TracingConstants() {
    }
}
