package com.rider.rideservice.security;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Binds {@code jwt.*} properties. {@code secret} must be at least 32 chars (HS256 requires a
 * 256-bit key); {@code expiryDays} only matters for tokens {@link JwtService#generateToken}
 * issues itself (local/test tooling) — production tokens are minted, and their own expiry set,
 * by the identity/auth service, not read back through this config.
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
