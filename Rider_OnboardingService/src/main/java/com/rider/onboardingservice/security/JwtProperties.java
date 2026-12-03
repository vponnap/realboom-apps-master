package com.rider.onboardingservice.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Ported from Rider_PricingService's security.JwtProperties — backs {@link JwtAuthFilter},
 * which guards /api/v1/internal/** only; runtime /api/v1/onboarding/{type}/** is public with the shared jwt.secret
 * convention used across the platform's microservices.
 */
@ConfigurationProperties(prefix = "jwt")
public record JwtProperties(String secret, long expiryDays) {

    public JwtProperties {
        if (secret == null || secret.isBlank()) {
            throw new IllegalStateException("jwt.secret must be configured");
        }
        if (secret.length() < 32) {
            throw new IllegalStateException("jwt.secret must be at least 32 characters for HS256");
        }
        if (expiryDays <= 0) {
            expiryDays = 30;
        }
    }
}
