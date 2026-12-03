package com.rider.onboardingservice.config;

import java.time.Duration;

/** Fixed timeouts and limits of the outbound WebClients built in {@link WebClientConfig}. */
public final class WebClientConstants {

    /** TCP connect timeout of every client. */
    public static final int CONNECT_TIMEOUT_MS = 5_000;
    /** Read and write idle timeouts of the regular clients. */
    public static final int READ_WRITE_TIMEOUT_MS = 10_000;
    /** Response timeout of the regular clients. */
    public static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(10);
    /** Response, read and write timeout of the Rider_DMS client (DMS scans each upload before answering). */
    public static final int DMS_TIMEOUT_SECONDS = 60;
    /** In-memory buffer of the Rider_DMS client, above the 10 MB DMS file limit. */
    public static final int DMS_MAX_IN_MEMORY_BYTES = 12 * 1024 * 1024;
    /** Lifetime of a minted service-identity token; one is minted per request, so it only has to outlast one call. */
    public static final Duration SERVICE_TOKEN_TTL = Duration.ofMinutes(5);

    private WebClientConstants() {
    }
}
