package com.matrimonial.api.dto;

/**
 * What a client needs to know before anyone has signed in: whether to offer "Create account" and how the plans screen
 * behaves. Nothing secret, and the same for every caller.
 */
public record SelfRegistrationConfigResponse(boolean enabled, boolean passwordAtSignup, boolean requireMobileVerification,
                                             boolean showPlans, boolean selfPurchaseEnabled, boolean activationRequired,
                                             String defaultOrganizationCode, String defaultCountryCode) {
}
