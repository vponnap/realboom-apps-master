package com.rider.rideservice.security;

/**
 * Authenticated caller, resolved from the JWT bearer token by {@link JwtAuthenticationFilter}
 * and made available to controllers via {@code @AuthenticationPrincipal}. Backs ownership
 * checks (e.g. a rider cancelling their own ride, {@link com.rider.rideservice.chat.service.RideParticipantAccess}).
 *
 * @param userId subject claim from the JWT — the calling customer's or driver's own id.
 * @param role   "role" claim from the JWT — e.g. CUSTOMER, DRIVER, ADMIN.
 * @param tenantId organization of the caller's session (JWT {@code tenantId} claim; for the backend
 *                 {@code SERVICE} identity the organization it forwards on behalf of a user), may be null
 */
public record AuthPrincipal(String userId, String role, String tenantId) {

    /** A caller whose session carries no organization. */
    public AuthPrincipal(String userId, String role) {
        this(userId, role, null);
    }

    public boolean isCustomer() {
        return "CUSTOMER".equals(role);
    }

    public boolean isDriver() {
        return "DRIVER".equals(role);
    }
}
