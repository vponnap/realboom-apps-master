package com.railcab.wallet.adapter.out.workflow;

/** Wire constants of the Rider_WorkflowService change-request call: path, auth scheme and request/response field names. */
final class WorkflowClientConstants {

    private WorkflowClientConstants() {
    }

    static final String SUBMIT_PATH = "/api/v1/workflow/change-requests";
    static final String BEARER_PREFIX = "Bearer ";
    /** Trailing slashes stripped from the configured base URL. */
    static final String TRAILING_SLASHES = "/+$";

    // ---- request fields ----
    static final String FIELD_SUBJECT_TYPE = "subjectType";
    static final String FIELD_SUBJECT_ID = "subjectId";
    static final String FIELD_TITLE = "title";
    static final String FIELD_SUMMARY = "summary";
    static final String FIELD_BEFORE = "before";
    static final String FIELD_AFTER = "after";
    static final String FIELD_CALLBACK_URL = "callbackUrl";
    static final String FIELD_FLOW_KEY = "flowKey";

    // ---- response fields ----
    static final String RESPONSE_OBJECT = "object";
    static final String RESPONSE_REQUEST = "request";
    static final String RESPONSE_ID = "id";
    static final String RESPONSE_STATUS = "status";
    /** Status assumed when the answer carries none. */
    static final String DEFAULT_STATUS = "PENDING";
}
