package com.rider.onboardingservice.security;

/**
 * Ported from Rider_PricingService's security.AuthPrincipal. Used by BOTH filter chains
 * (attached under different request attribute names — see AdminJwtAuthFilter/JwtAuthFilter)
 * so controllers can read the calling principal's userId/role, e.g. for audit fields like
 * "who published this schema version".
 *
 * @param userId   the JWT subject
 * @param role     the JWT role claim
 * @param tenantId the organization of the session (JWT {@code tenantId} claim; for the backend SERVICE identity the
 *                 organization it forwards in {@code X-Tenant-Id}), or null
 */
public record AuthPrincipal(String userId, String role, String tenantId) {

    /** A caller with no organization. */
    public AuthPrincipal(String userId, String role) {
        this(userId, role, null);
    }

    public boolean isAdmin() {
        return "ADMIN".equalsIgnoreCase(role) || "SUPER_ADMIN".equalsIgnoreCase(role);
    }
}
