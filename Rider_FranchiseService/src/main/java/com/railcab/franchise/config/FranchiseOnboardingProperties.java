package com.railcab.franchise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import com.railcab.franchise.domain.onboarding.OnboardingSettings;

/**
 * Franchise onboarding settings ({@code franchise.onboarding.*}).
 *
 * @param enforce while true (the default), a franchise that is still ONBOARDING cannot add agents until an administrator activates it;
 *                false lets a deployment switch the gate off without a release
 */
@ConfigurationProperties(prefix = "franchise.onboarding")
public record FranchiseOnboardingProperties(@DefaultValue("true") boolean enforce) {

    /** The settings the onboarding feature works with. */
    public OnboardingSettings toSettings() {
        return new OnboardingSettings(enforce);
    }
}
