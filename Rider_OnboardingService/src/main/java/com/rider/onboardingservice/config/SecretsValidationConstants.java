package com.rider.onboardingservice.config;

import java.util.List;
import java.util.Set;

/** Property names, thresholds and known placeholders used by {@link StartupSecretsValidator}. */
public final class SecretsValidationConstants {

    /** Minimum length, in bytes, of a signing secret or shared service token. */
    public static final int MIN_SECRET_BYTES = 32;

    /** Profiles in which placeholder or short secrets are tolerated (local development and tests only). */
    public static final Set<String> RELAXED_PROFILES = Set.of("local", "dev", "test");

    /** Literal values that were shipped as defaults or dev placeholders and must never run outside {@link #RELAXED_PROFILES}. */
    public static final Set<String> KNOWN_PLACEHOLDERS = Set.of(
            "rider-admin-super-secret-key-change-in-production-min-256bit",
            "local-rider-service-token",
            "railcab-gateway-forward-secret-change-in-production",
            "dev-secret-key-for-local-testing-only-not-for-production",
            "dev-internal-secret-key-min-32-bytes-long",
            "rider");

    /** Any value containing one of these markers is treated as a placeholder. */
    public static final List<String> PLACEHOLDER_MARKERS = List.of("change-in-production", "change-me", "dev-only");

    /** Secrets that must be at least {@link #MIN_SECRET_BYTES} bytes and not a placeholder. */
    public static final List<String> STRONG_SECRET_PROPERTIES = List.of(
            "app.security.jwt-secret",
            "jwt.secret",
            "rider.internal.service-token");

    /** Secrets that only need to be present and not a placeholder (for example a database password). */
    public static final List<String> NON_BLANK_SECRET_PROPERTIES = List.of(
            "spring.datasource.password");

    private SecretsValidationConstants() {
    }
}
