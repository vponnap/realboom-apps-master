package com.railcab.franchise.domain.onboarding;

/**
 * Whether a franchise has finished onboarding. A franchise opened from release V16 on starts ONBOARDING and cannot add agents
 * until an administrator activates it; franchises that existed before are ONBOARDED.
 */
public enum OnboardingStatus {
    ONBOARDING,
    ONBOARDED
}
