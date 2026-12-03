package com.railcab.franchise.domain.onboarding;

/**
 * How franchise onboarding behaves.
 *
 * @param enforce while true, a franchise that is still ONBOARDING cannot add agents (409 {@code franchiseOnboarding.notActive})
 */
public record OnboardingSettings(boolean enforce) {
}
