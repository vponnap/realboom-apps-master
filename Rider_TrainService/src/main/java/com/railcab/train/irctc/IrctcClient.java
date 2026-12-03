package com.railcab.train.irctc;

import com.fasterxml.jackson.databind.JsonNode;

import java.time.Duration;
import java.util.Map;

/**
 * Raw HTTP transport to the IRCTC web services (basic auth, caller-supplied timeout). Business
 * endpoints (search, booking, cancellation, ...) are built on top of this by their own features.
 */
public interface IrctcClient {

    /** Endpoint configuration. */
    IrctcProperties properties();

    /** GET returning a typed outcome. Preferred wherever the caller must tell a timeout from a rejection. */
    IrctcResult getResult(String url, Map<String, String> params, Duration timeout);

    /** POST returning a typed outcome. */
    IrctcResult postResult(String url, Object body, Duration timeout);

    /**
     * GET returning only the body, or {@code null} on any failure. Convenience for read-only enquiries
     * where "no data" is handled the same whatever the cause.
     */
    default JsonNode get(String url, Map<String, String> params, Duration timeout) {
        return getResult(url, params, timeout).body();
    }

    /** POST returning only the body, or {@code null} on any failure. */
    default JsonNode post(String url, Object body, Duration timeout) {
        return postResult(url, body, timeout).body();
    }
}
