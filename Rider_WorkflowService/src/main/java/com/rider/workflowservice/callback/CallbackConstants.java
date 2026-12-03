package com.rider.workflowservice.callback;

import com.rider.workflowservice.common.CommonConstants;

/** Names and limits of the end-of-flow callback outbox. */
public final class CallbackConstants {

    public static final String STATUS_PENDING = "PENDING";
    public static final String STATUS_DELIVERED = "DELIVERED";
    public static final String STATUS_FAILED = "FAILED";

    /** Header the owner uses to recognise a repeated delivery of the same decision. */
    public static final String IDEMPOTENCY_HEADER = CommonConstants.IDEMPOTENCY_HEADER;

    public static final String JOB_LOCK = "callback-delivery";
    public static final long JOB_LOCK_LEASE_MILLIS = 4 * 60_000L;
    /** How long a row is kept to the attempt that took it, so no other worker or instance sends it meanwhile. */
    public static final long CLAIM_MILLIS = 2 * 60_000L;
    public static final int JOB_BATCH = 50;
    public static final int MAX_ERROR = 500;
    public static final long MAX_BACKOFF_MILLIS = 24L * 60 * 60 * 1000;

    private CallbackConstants() {
    }
}
