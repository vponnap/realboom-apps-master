package com.rider.onboardingservice.domain;

/** Fixed codes of the onboarding domain shared by the service, controller and configuration layers. */
public final class OnboardingDomainConstants {

    /** Built-in onboarding type codes. */
    public static final String TYPE_CUSTOMER = "CUSTOMER";
    public static final String TYPE_DRIVER = "DRIVER";

    /** Workflow subject type of an onboarding submission. */
    public static final String SUBJECT_TYPE = "ONBOARDING_SUBMISSION";

    /** Review decisions exchanged with Rider_WorkflowService. */
    public static final String DECISION_APPROVED = "APPROVED";
    public static final String DECISION_REJECTED = "REJECTED";

    private OnboardingDomainConstants() {
    }
}
