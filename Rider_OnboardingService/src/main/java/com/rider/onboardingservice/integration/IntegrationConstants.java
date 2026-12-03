package com.rider.onboardingservice.integration;

import java.time.Duration;

/** Call timeouts, attempts and resilient-caller names of the downstream services (see {@link OutboundCallProfiles}). */
public final class IntegrationConstants {

    /** Call timeouts; each sits just above the matching Netty response timeout. */
    public static final Duration SHORT_CALL_TIMEOUT = Duration.ofSeconds(12);
    public static final Duration DMS_UPLOAD_CALL_TIMEOUT = Duration.ofSeconds(65);
    public static final Duration DMS_READ_CALL_TIMEOUT = Duration.ofSeconds(30);
    public static final Duration NMS_CALL_TIMEOUT = Duration.ofSeconds(8);

    /** Attempts: retried calls, and calls that are never repeated. */
    public static final int RETRYING_MAX_ATTEMPTS = 2;
    public static final int SINGLE_ATTEMPT = 1;

    /** Resilient-caller names. */
    public static final String CALLER_WORKFLOW = "workflow";
    public static final String CALLER_UAM = "uam";
    public static final String CALLER_CUSTOMER_SERVICE = "customer-service";
    public static final String CALLER_MATRIMONY_SERVICE = "matrimony-service";
    public static final String CALLER_DISPATCH_SERVICE = "dispatch-service";
    public static final String CALLER_DMS_UPLOAD = "dms-upload";
    public static final String CALLER_DMS_READ = "dms-read";
    public static final String CALLER_NMS = "nms";
    public static final String CALLER_FRANCHISE = "franchise";

    private IntegrationConstants() {
    }
}
