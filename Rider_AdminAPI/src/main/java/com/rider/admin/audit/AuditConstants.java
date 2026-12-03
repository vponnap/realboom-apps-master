package com.rider.admin.audit;

/** Fixed values of the admin audit capture. */
public final class AuditConstants {

    private AuditConstants() {
    }

    /** Micrometer counter incremented whenever audit capture fails; tagged by {@link #METRIC_STAGE_TAG}. */
    public static final String FAILURE_METRIC = "rider.admin.audit.capture.failures";
    public static final String METRIC_STAGE_TAG = "stage";
    public static final String STAGE_PERSIST = "persist";
    public static final String STAGE_REQUEST_PARSE = "request-parse";
    public static final String STAGE_RESPONSE_PARSE = "response-parse";

    /** Cap on the cached request body (64 KB), guarding against large uploads. */
    public static final int MAX_PAYLOAD_BYTES = 65_536;

    /** Only requests under this path are audited. */
    public static final String AUDITED_PATH_PREFIX = "/api/v1/";

    /** Client-supplied request id; one is generated when absent. */
    public static final String REQUEST_ID_HEADER = "X-Request-Id";
}
