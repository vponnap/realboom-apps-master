package com.rider.workflowservice.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Ported verbatim from Rider_PricingService's security.JwtProperties. Same property name
 * (jwt.secret) as every other Rider_* service so a token issued anywhere in the system
 * validates here too — this service never issues tokens, only verifies them.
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
