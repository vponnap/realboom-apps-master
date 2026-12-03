package com.rider.onboardingservice.service;

/** Fixed values of the "which accounts were approved" lookup (see {@link ApprovedSubjectsService}). */
public final class ApprovedSubjectsConstants {

    /** Internal endpoint (service identity only, under the /api/v1/internal prefix). */
    public static final String APPROVED_SUBJECTS_PATH = "/api/v1/internal/submissions/approved-subjects";

    /** Most account ids one call may ask about (one page of an admin list is far fewer). */
    public static final int MAX_SUBJECT_IDS = 200;

    /** Error messages. */
    public static final String MSG_TYPE_REQUIRED = "The onboarding type is required.";
    public static final String MSG_TOO_MANY = "Ask about at most " + MAX_SUBJECT_IDS + " accounts at a time.";

    private ApprovedSubjectsConstants() {
    }
}
