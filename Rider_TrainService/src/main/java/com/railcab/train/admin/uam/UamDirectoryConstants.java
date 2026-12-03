package com.railcab.train.admin.uam;

import java.time.Duration;

/** Fixed values of the UAM-backed user directory. */
public final class UamDirectoryConstants {

    /** Name of the downstream in resilience metrics and exceptions. */
    public static final String DOWNSTREAM = "uam";
    /** UAM's batch lookup path (relative to the UAM base URL). */
    public static final String BATCH_PATH = "/api/v1/uam/users/batch";
    /** Query parameter carrying the comma separated user ids. */
    public static final String IDS_PARAM = "ids";
    /** Subject of the service token this service presents to UAM. */
    public static final String TOKEN_SUBJECT = "train-service";
    /** Lifetime of one service token; a fresh one is minted per call, so it only has to outlive the call. */
    public static final Duration TOKEN_TTL = Duration.ofMinutes(2);
    /** Name of the circuit breaker / bulkhead instance. */
    public static final String CALLER_NAME = "uam-directory";

    private UamDirectoryConstants() {
    }
}
