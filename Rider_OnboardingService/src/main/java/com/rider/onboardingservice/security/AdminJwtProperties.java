package com.rider.onboardingservice.security;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Copied from Rider_AdminAPI's shared.config.JwtProperties (adapted package/name to
 * AdminJwtProperties to avoid colliding with this service's own shared-secret
 * {@link JwtProperties}). Same {@code app.security} property prefix/field names as AdminAPI
 * so an admin session token issued there validates here with the identical secret value —
 * see application.properties for the deployment note.
 */
@Data
@ConfigurationProperties(prefix = "app.security")
public class AdminJwtProperties {
    private String jwtSecret;
    private long expirySeconds = 900;
    private long refreshExpirySeconds = 604800;
}
