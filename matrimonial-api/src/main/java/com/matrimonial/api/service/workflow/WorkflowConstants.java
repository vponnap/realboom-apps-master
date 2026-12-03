package com.matrimonial.api.service.workflow;

/** Fixed names used when talking to Rider_WorkflowService. */
public final class WorkflowConstants {

    public static final String START_PATH = "/api/v1/workflow/processes/{processKey}/instances";
    public static final String CALLBACK_PATH = "/api/v1/internal/workflow/callback";

    public static final String PROFILE_REVIEW_PROCESS = "matrimony-profile-review";
    public static final String SUBJECT_PROFILE_REVIEW = "PROFILE_REVIEW";

    public static final String PHOTO_VERIFICATION_PROCESS = "matrimony-photo-verification";
    public static final String SUBJECT_PHOTO_VERIFICATION = "PHOTO_VERIFICATION";

    public static final String RM_CASE_PROCESS = "matrimony-rm-case";
    public static final String SUBJECT_RM_CASE = "RM_CASE";
    /** Callback decision saying who a case ticket was allocated to. */
    public static final String DECISION_ALLOCATED = "ALLOCATED";
    public static final String VAR_ALLOCATED_TO = "allocatedTo";

    public static final String DECISION_APPROVED = "APPROVED";
    public static final String DECISION_REJECTED = "REJECTED";

    /** Process variables the workflow service sets on a decided flow. */
    public static final String VAR_REASON = "reason";
    public static final String VAR_DECIDED_BY = "decidedBy";
    /** Recorded as the reviewer when the workflow did not say who decided. */
    public static final String FALLBACK_REVIEWER = "workflow";
    public static final String DEFAULT_REJECTION_REASON = "Rejected in workflow review";

    private WorkflowConstants() {
    }
}
