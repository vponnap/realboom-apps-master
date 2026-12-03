package com.rider.workflowservice.changerequest;

import com.rider.workflowservice.common.CommonConstants;

/** Names, limits and defaults of the maker-checker change request feature. */
public final class ChangeRequestConstants {

    /** The bundled process that reviews a change when the maker names no other {@code flowKey}. */
    public static final String DEFAULT_FLOW_KEY = "change-approval";

    /** Process variable: the change request this instance reviews. */
    public static final String VAR_CHANGE_REQUEST_ID = "changeRequestId";
    /** Process variable: the short reference shown in task lists and notifications (the request id). */
    public static final String VAR_REFERENCE = CommonConstants.VAR_REFERENCE;
    /** Process variable the review step is completed with: APPROVED or REJECTED. */
    public static final String VAR_DECISION = CommonConstants.VAR_DECISION;
    /** Process variable carrying the checker's comment on the decision. */
    public static final String VAR_REASON = CommonConstants.VAR_REASON;
    public static final String DECISION_APPROVED = "APPROVED";
    public static final String DECISION_REJECTED = "REJECTED";

    /** Largest accepted snapshot (before or after), as UTF-8 bytes of its JSON text. */
    public static final int MAX_SNAPSHOT_BYTES = 256 * 1024;
    public static final int MAX_SUBJECT_TYPE = 60;
    public static final int MAX_SUBJECT_ID = 120;
    public static final int MAX_TITLE = 200;
    public static final int MAX_CALLBACK_URL = 500;
    public static final int MAX_ERROR = 500;
    public static final int MAX_FLOW_KEY = 100;
    /** Longest summary or comment (maker's or checker's), in characters. */
    public static final int MAX_TEXT = 4000;

    /** Largest page the list endpoint returns. */
    public static final int MAX_PAGE_SIZE = 100;
    public static final int DEFAULT_PAGE_SIZE = 20;

    /** Lease name in {@code workflow_locks} so one instance at a time runs the apply / reconcile job. */
    public static final String APPLY_LOCK = "change-request-apply";
    /** How long one run of the job holds the lease; longer than any run should take. */
    public static final long APPLY_LOCK_LEASE_MILLIS = 4 * 60_000L;
    /** Most requests one run of the job works on. */
    public static final int JOB_BATCH = 50;
    /** How long an in-flight apply call keeps its row to itself, so no other worker repeats it meanwhile. */
    public static final long APPLY_CLAIM_MILLIS = 2 * 60_000L;

    /** Timeline entry types for the apply result, kept in {@code workflow_change_request_events}. */
    public static final String EVENT_APPLIED = "CHANGE_APPLIED";
    public static final String EVENT_STALE = "CHANGE_STALE";
    public static final String EVENT_APPLY_FAILED = "CHANGE_APPLY_FAILED";

    private ChangeRequestConstants() {
    }
}
