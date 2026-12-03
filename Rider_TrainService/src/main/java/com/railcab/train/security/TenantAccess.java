package com.railcab.train.security;

import java.util.function.Supplier;

import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;

/**
 * Which organization's records the current caller may reach. A record carries the organization it was created in
 * ({@code tenantId}); a caller with an organization sees that organization's records plus records with none (stored
 * before organizations), a backend service caller with none (and work with no caller at all, such as a scheduled job
 * or a signed web-view link) is not limited, and a user whose session has no organization sees only records that have
 * none.
 *
 * <p>Work that runs on another thread on behalf of a user (the report-job runner) carries that user's scope with
 * {@link #callAs(Scope, Supplier)}.
 */
public final class TenantAccess {

    private static final ThreadLocal<Scope> OVERRIDE = new ThreadLocal<>();

    private TenantAccess() {
    }

    /** What the current caller is limited to. */
    public record Scope(boolean unrestricted, String tenantId) {

        public boolean hasTenant() {
            return StringUtils.hasText(tenantId);
        }

        /** True when a record of {@code resourceTenantId} is within this scope. */
        public boolean allows(String resourceTenantId) {
            return unrestricted || !StringUtils.hasText(resourceTenantId) || (hasTenant() && tenantId.equals(resourceTenantId));
        }
    }

    public static Scope scope() {
        Scope forced = OVERRIDE.get();
        if (forced != null) {
            return forced;
        }
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !auth.isAuthenticated() || auth instanceof AnonymousAuthenticationToken) {
            return new Scope(true, null);
        }
        if (auth.getDetails() instanceof String tenant && StringUtils.hasText(tenant)) {
            return new Scope(false, tenant.trim());
        }
        boolean service = auth.getAuthorities().stream().anyMatch(a -> TenantConstants.SERVICE_AUTHORITY.equals(a.getAuthority()));
        return new Scope(service, null);
    }

    /** The scope of a user acting in {@code tenantId} (null = a user whose session has no organization). */
    public static Scope userScope(String tenantId) {
        return new Scope(false, StringUtils.hasText(tenantId) ? tenantId.trim() : null);
    }

    /** The organization to store on a new record: the caller's, or null when the caller has none. */
    public static String stamp() {
        Scope scope = scope();
        return scope.hasTenant() ? scope.tenantId() : null;
    }

    /** True when the current caller may reach a record of the given organization. */
    public static boolean canSee(String resourceTenantId) {
        return scope().allows(resourceTenantId);
    }

    /** Runs {@code action} with {@code scope} as the caller's scope on this thread, then restores the previous one. */
    public static <T> T callAs(Scope scope, Supplier<T> action) {
        Scope previous = OVERRIDE.get();
        OVERRIDE.set(scope);
        try {
            return action.get();
        } finally {
            if (previous == null) {
                OVERRIDE.remove();
            } else {
                OVERRIDE.set(previous);
            }
        }
    }

    /** Void variant of {@link #callAs(Scope, Supplier)}. */
    public static void runAs(Scope scope, Runnable action) {
        callAs(scope, () -> {
            action.run();
            return null;
        });
    }

    /** For query SpEL: true when the caller is not limited to an organization. */
    public static boolean unrestricted() {
        return scope().unrestricted();
    }

    /** For query SpEL: the caller's organization, or null. */
    public static String tenantId() {
        return scope().tenantId();
    }
}
