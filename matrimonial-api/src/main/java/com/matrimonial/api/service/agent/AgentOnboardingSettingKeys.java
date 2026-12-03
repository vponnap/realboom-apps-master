package com.matrimonial.api.service.agent;

/** Keys of the agent onboarding settings in Rider_ConfigService (Admin > Settings, category "Matrimony onboarding"). */
public final class AgentOnboardingSettingKeys {

    public static final String APPROVAL_REQUIRED = "matrimony.agentOnboarding.approvalRequired";
    public static final String CONSENT_REQUIRED = "matrimony.agentOnboarding.consentRequired";
    public static final String PLAN_REQUIRED = "matrimony.agentOnboarding.planRequired";
    public static final String PROFILE_REVIEW_REQUIRED = "matrimony.agentOnboarding.profileReviewRequired";
    public static final String OFFLINE_PAYMENT_MODES = "matrimony.agentOnboarding.offlinePaymentModes";

    private AgentOnboardingSettingKeys() {
    }
}
