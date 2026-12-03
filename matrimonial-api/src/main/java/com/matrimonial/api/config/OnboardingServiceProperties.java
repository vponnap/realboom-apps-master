package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Where Rider_OnboardingService is. After an agent adds a customer, a copy of the signup is recorded there (its answers
 * stored with every other onboarding) on a best-effort basis; see {@code OnboardingRecordClient}.
 */
@Data
@ConfigurationProperties(prefix = "app.onboarding-service")
public class OnboardingServiceProperties {

    /** Whether agent signups are recorded in the onboarding service. */
    private boolean recordAgentSignups = true;

    /** Base URL of Rider_OnboardingService, without the {@code /api/v1} prefix. */
    private String baseUrl = "http://localhost:9112";

    /** Per-call timeout in milliseconds. */
    private long timeoutMs = 5000;
}
