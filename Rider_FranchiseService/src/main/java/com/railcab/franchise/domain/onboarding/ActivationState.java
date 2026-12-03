package com.railcab.franchise.domain.onboarding;

import java.time.Instant;

/** A franchise's onboarding status and, once activated, when and by whom. */
public record ActivationState(OnboardingStatus status, Instant activatedAt, String activatedBy) {
}
