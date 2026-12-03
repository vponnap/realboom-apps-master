package com.rider.onboardingservice.service;

/**
 * Keys of the onboarding settings in Rider_ConfigService's catalogue ({@code config-definitions.json}).
 * The names are queryable history there; never rename them.
 */
public final class OnboardingSettingKeys {

    /** Comma-separated NMS channels the applicant is notified on. */
    public static final String NOTIFICATION_CHANNELS = "onboarding.notificationChannels";

    private OnboardingSettingKeys() {
    }
}
