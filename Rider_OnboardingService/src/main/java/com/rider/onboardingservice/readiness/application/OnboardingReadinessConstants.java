package com.rider.onboardingservice.readiness.application;

import com.rider.onboardingservice.domain.OnboardingDomainConstants;
import com.rider.onboardingservice.integration.provisioning.ApplicationProvisioningConstants;

import java.util.List;
import java.util.Map;

/**
 * Fixed values of the onboarding readiness report (docs/APPLICATION_READINESS.md): check ids, message keys, the Rider_Web
 * fix routes, the reasons given for UNKNOWN, and which onboarding types belong to which business application.
 */
public final class OnboardingReadinessConstants {

    /** Service name in the report. */
    public static final String SERVICE = "onboarding";

    /** Check ids (never renamed once released). */
    public static final String CHECK_TYPE_ACTIVE = "ONBOARDING_TYPE_ACTIVE";
    public static final String CHECK_SCHEMA_PUBLISHED = "ONBOARDING_SCHEMA_PUBLISHED";
    public static final String CHECK_REVIEW_PROCESS_AVAILABLE = "ONBOARDING_REVIEW_PROCESS_AVAILABLE";

    /** Message key bases; the status in lower case is appended. */
    public static final String KEY_TYPE_ACTIVE = "readiness.onboarding.typeActive";
    public static final String KEY_SCHEMA_PUBLISHED = "readiness.onboarding.schemaPublished";
    public static final String KEY_REVIEW_PROCESS_AVAILABLE = "readiness.onboarding.reviewProcessAvailable";

    /** Rider_Web route of the onboarding forms screen; {@code ?application=<CODE>} is appended. */
    public static final String FIX_PATH_ONBOARDING_FORMS = "/onboarding-forms";
    public static final String APPLICATION_QUERY = "?application=";

    /** Param names. */
    public static final String PARAM_EXPECTED_TYPES = "expectedTypes";
    public static final String PARAM_ACTIVE_TYPES = "activeTypes";
    public static final String PARAM_PUBLISHED_TYPES = "publishedTypes";
    public static final String PARAM_MISSING_TYPES = "missingTypes";
    public static final String PARAM_PROCESS_KEYS = "processKeys";
    public static final String PARAM_MISSING_KEYS = "missingKeys";
    public static final String PARAM_REVIEWED_TYPES = "reviewedTypes";
    public static final String PARAM_REASON = "reason";

    /** Reasons given in {@link #PARAM_REASON}. */
    public static final String REASON_NO_ACTIVE_TYPE = "NO_ACTIVE_TYPE";
    public static final String REASON_NO_REVIEWED_TYPE = "NO_REVIEWED_TYPE";
    /** Rider_WorkflowService could not say whether the review processes exist (down, error status or circuit open). */
    public static final String REASON_WORKFLOW_UNAVAILABLE = "WORKFLOW_UNAVAILABLE";
    public static final String REASON_TIMEOUT = "TIMEOUT";
    public static final String REASON_EVALUATION_FAILED = "EVALUATION_FAILED";

    /** Separator of a list inside one param value. */
    public static final String LIST_SEPARATOR = ",";

    /** Business application code of the ride-hailing app in Rider_UAM's catalogue. */
    public static final String RIDER_APPLICATION_CODE = "BESTRIDE_RIDER_APP";

    /**
     * Onboarding types per business application, in report order. The matrimony code is the one provisioning uses
     * ({@link ApplicationProvisioningConstants#MATRIMONY_APPLICATION_CODE}); an application not listed has no onboarding
     * types, so every onboarding check is NOT_APPLICABLE for it.
     */
    public static final Map<String, List<String>> TYPES_BY_APPLICATION = Map.of(
            ApplicationProvisioningConstants.MATRIMONY_APPLICATION_CODE, List.of(
                    ApplicationProvisioningConstants.MATRIMONY_MEMBER_TYPE,
                    ApplicationProvisioningConstants.MATRIMONY_AGENT_MEMBER_TYPE),
            RIDER_APPLICATION_CODE, List.of(
                    OnboardingDomainConstants.TYPE_CUSTOMER,
                    OnboardingDomainConstants.TYPE_DRIVER));

    private OnboardingReadinessConstants() {
    }
}
