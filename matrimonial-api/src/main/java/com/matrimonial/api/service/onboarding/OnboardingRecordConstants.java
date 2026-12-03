package com.matrimonial.api.service.onboarding;

/** Wire values of recording an agent-added customer's signup in Rider_OnboardingService. */
public final class OnboardingRecordConstants {

    /** Internal endpoint of Rider_OnboardingService (backend service identity only). */
    public static final String RECORD_PATH = "/api/v1/internal/submissions/record";

    /** Onboarding type whose form the ops "Add customer" screen draws. */
    public static final String AGENT_MEMBER_TYPE = "MATRIMONY_AGENT_MEMBER";

    /** Where the signup was completed, as told to the onboarding service. */
    public static final String SOURCE_AGENT = "AGENT";

    /** Request body fields. */
    public static final String FIELD_TYPE_CODE = "typeCode";
    public static final String FIELD_SUBJECT_ID = "subjectId";
    public static final String FIELD_ANSWERS = "answers";
    public static final String FIELD_SOURCE = "source";

    /** Answer keys of the form's account step (the profile answers use the profile's own field names). */
    public static final String ANSWER_EMAIL = "email";
    public static final String ANSWER_MOBILE = "mobile";

    /** Name of the resilient caller (breaker/bulkhead metrics). */
    public static final String CALLER = "onboarding-service";

    /** Attempts per record call; the call is an upsert on the onboarding side, so a repeat is safe. */
    public static final int MAX_ATTEMPTS = 2;

    private OnboardingRecordConstants() {
    }
}
