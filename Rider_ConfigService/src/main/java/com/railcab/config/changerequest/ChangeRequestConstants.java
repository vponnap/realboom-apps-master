package com.railcab.config.changerequest;

/** Fixed values of the change-request exchange with Rider_WorkflowService (submit call and apply callback). */
public final class ChangeRequestConstants {

    private ChangeRequestConstants() {
    }

    /** Workflow endpoint that creates a change request. */
    public static final String SUBMIT_PATH = "/api/v1/workflow/change-requests";

    /** Message when the approval service can not be reached or answered with a server error. */
    public static final String WORKFLOW_UNAVAILABLE_MESSAGE = "The approval service is unavailable. Nothing was changed.";

    /* Top-level fields of the apply callback body Workflow sends. */
    public static final String FIELD_CHANGE_REQUEST_ID = "changeRequestId";
    public static final String FIELD_BEFORE_HASH = "beforeHash";
    public static final String FIELD_APPROVED_BY = "approvedBy";
    public static final String FIELD_SUBJECT_TYPE = "subjectType";
    public static final String FIELD_SUBJECT_ID = "subjectId";
    public static final String FIELD_AFTER = "after";
}
