package com.rider.admin.shared.config;

import java.time.Duration;

/** Fixed timeouts and identity of the outbound WebClients built in this package. */
public final class WebClientConstants {

    private WebClientConstants() {
    }

    /** Response timeout of the downstream WebClients. */
    public static final Duration RESPONSE_TIMEOUT = Duration.ofSeconds(10);

    /** Connect timeout of the Workflow WebClient. */
    public static final int WORKFLOW_CONNECT_TIMEOUT_MS = 5_000;

    /** Read and write timeout of the Workflow WebClient. */
    public static final int WORKFLOW_READ_WRITE_TIMEOUT_MS = 10_000;

    /** Lifetime of the long-lived service token the Workflow WebClient sends. */
    public static final Duration WORKFLOW_SERVICE_TOKEN_TTL = Duration.ofDays(30);

    /** Subject of the service token the Workflow WebClient sends. */
    public static final String WORKFLOW_SERVICE_SUBJECT = "rider-admin-api";

    /** Role claim of the service token the Workflow WebClient sends. */
    public static final String WORKFLOW_SERVICE_ROLE = "SERVICE";
}
