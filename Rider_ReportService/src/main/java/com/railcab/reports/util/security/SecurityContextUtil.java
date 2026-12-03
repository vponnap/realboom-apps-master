package com.railcab.reports.util.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.reports.security.ReportsPrincipal;

/**
 * Reads the caller published by {@code GatewayAuthFilter} from the Spring {@code SecurityContext}.
 *
 * <p>The "user" of this service is the platform user id ({@code X-User-Id}); the original service identified people by
 * their identity-provider username. Records written before the migration still carry usernames; new records carry user
 * ids.
 */
public final class SecurityContextUtil {

    private SecurityContextUtil() {
    }

    /** The user id of the caller, or null outside an authenticated request (background work, system jobs). */
    public static String currentUserIdOrNull() {
        ReportsPrincipal user = currentUserOrNull();
        return user == null ? null : user.userId();
    }

    /** The caller, or null outside an authenticated request. */
    public static ReportsPrincipal currentUserOrNull() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication != null && authentication.getPrincipal() instanceof ReportsPrincipal user) {
            return user;
        }
        return null;
    }

    /** The user id of the caller, or {@code defaultUserId} when there is none (for example a scheduled run). */
    public static String currentUserIdOrDefault(String defaultUserId) {
        String userId = currentUserIdOrNull();
        return userId != null && !userId.isBlank() ? userId : defaultUserId;
    }

    /**
     * The user id of the caller.
     *
     * @throws IllegalStateException when no authenticated caller is present
     */
    public static String currentUserIdOrThrow() {
        String userId = currentUserIdOrNull();
        if (userId == null || userId.isBlank()) {
            throw new IllegalStateException("Authenticated user is required");
        }
        return userId;
    }

    /** The caller. @throws IllegalStateException when no authenticated caller is present */
    public static ReportsPrincipal currentUserOrThrow() {
        ReportsPrincipal user = currentUserOrNull();
        if (user == null) {
            throw new IllegalStateException("Authenticated user is required");
        }
        return user;
    }

    /** A stable name for the caller, used as a rate-limit subject: {@code <tenant>:<user>} or null when anonymous. */
    public static String currentPrincipalNameOrNull() {
        ReportsPrincipal user = currentUserOrNull();
        if (user == null) {
            return null;
        }
        return user.hasTenant() ? user.tenantId() + ":" + user.userId() : user.userId();
    }
}
