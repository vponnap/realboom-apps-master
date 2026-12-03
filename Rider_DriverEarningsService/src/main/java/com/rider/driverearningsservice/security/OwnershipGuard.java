package com.rider.driverearningsservice.security;

import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.context.SecurityContextHolder;

/**
 * Extracts the authenticated principal from the security context and enforces
 * resource-ownership checks — a caller may only access their own data.
 * Ported from the same pattern in Rider_PaymentService/Rider_RideService.
 */
public final class OwnershipGuard {

    private OwnershipGuard() {}

    public static AuthPrincipal currentPrincipal() {
        var auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal principal)) {
            throw new AccessDeniedException("Not authenticated");
        }
        return principal;
    }

    public static String currentUserId() {
        return currentPrincipal().userId();
    }

    public static void requireSelf(String resourceOwnerId) {
        String callerId = currentPrincipal().userId();
        if (!callerId.equals(resourceOwnerId)) {
            throw new AccessDeniedException("Access denied: you may only access your own data");
        }
    }
}
