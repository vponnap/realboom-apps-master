package com.rider.admin.support;

/** Fixed values of the support-ticket resolution review with Rider_WorkflowService. */
public final class SupportConstants {

    private SupportConstants() {
    }

    /** Workflow subject type of a support ticket. */
    public static final String SUBJECT_TYPE = "SUPPORT_TICKET";

    /** Workflow process used to review a proposed resolution. */
    public static final String REVIEW_PROCESS_KEY = "generic-review";

    /** Path Workflow calls back when a review completes (outside the /api/v1 prefix, guarded by InternalJwtAuthFilter). */
    public static final String WORKFLOW_CALLBACK_PATH = "/api/internal/workflow-callback";
}
