package com.rider.onboardingservice.integration.provisioning;

/** Wire values of Rider_UAM's internal self-signup organization endpoints, and the messages the applicant sees. */
public final class SelfSignupOrganizationConstants {

    /** Relative to the UAM base URL (which ends at "/api/v1/uam"). */
    public static final String ELIGIBLE_PATH = "/internal/self-signup-organizations";
    public static final String RESOLVE_PATH = "/internal/self-signup-organizations/resolve";
    public static final String PARAM_APPLICATION_CODE = "applicationCode";
    public static final String PARAM_ORGANIZATION_CODE = "organizationCode";

    /** Longest organization code accepted from the public body (UAM codes are 2-30 characters). */
    public static final int MAX_ORGANIZATION_CODE_LENGTH = 50;

    public static final String MSG_CODE_NOT_ELIGIBLE = "The selected organization is not available for this application.";
    public static final String MSG_CODE_REQUIRED = "organizationCode is required: choose one of the organizations offered for this application.";
    public static final String MSG_CODE_NOT_SUPPORTED = "This onboarding type does not take an organization choice.";
    public static final String MSG_CODE_INVALID = "organizationCode is not valid.";

    private SelfSignupOrganizationConstants() {
    }
}
