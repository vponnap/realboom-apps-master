package com.rider.onboardingservice.service;

import com.rider.onboardingservice.domain.SubmissionStatus;

import java.util.EnumSet;
import java.util.Set;

/** Fixed values of recording a signup that another service already completed (see {@link SubmissionRecordService}). */
public final class SubmissionRecordConstants {

    /** Internal endpoint (service identity only, under the /api/v1/internal prefix). */
    public static final String RECORD_PATH = "/api/v1/internal/submissions/record";

    /** Request limits. */
    public static final int MAX_TYPE_CODE_LENGTH = 64;
    public static final int MAX_SUBJECT_ID_LENGTH = 255;
    public static final int MAX_SOURCE_LENGTH = 40;
    /** A source label is an upper-case code such as AGENT. */
    public static final String SOURCE_PATTERN = "^[A-Z][A-Z0-9_]*$";
    /** Logged when the caller names no source. */
    public static final String UNKNOWN_SOURCE = "UNSPECIFIED";

    /** A submission whose review is running is never overwritten by a recorded copy. */
    public static final Set<SubmissionStatus> IN_REVIEW = EnumSet.of(SubmissionStatus.SUBMITTED, SubmissionStatus.UNDER_REVIEW);

    /** Error messages. */
    public static final String MSG_UNKNOWN_TYPE = "No onboarding type found with code '%s'.";
    public static final String MSG_INACTIVE_TYPE = "Onboarding type '%s' is not active.";
    public static final String MSG_IN_REVIEW = "A submission of type '%s' for this account is under review and can't be recorded over.";

    private SubmissionRecordConstants() {
    }
}
