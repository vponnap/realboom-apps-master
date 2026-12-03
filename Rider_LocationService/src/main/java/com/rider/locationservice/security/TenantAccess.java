package com.rider.locationservice.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;

/**
 * Which organization's records the current caller may reach. A record carries the organization it was created in
 * ({@code tenantId}); a caller with an organization sees that organization's records plus records with none (stored
 * before organizations), a backend {@code SERVICE} caller with none (and work with no caller at all, such as a
 * scheduled job) is not limited, and a user whose session has no organization sees only records that have none.
 */
public final class TenantAccess {

    private TenantAccess() {
    }

    /** What the current caller is limited to: everything, one organization (plus unowned records), or unowned records only. */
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
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth == null || !(auth.getPrincipal() instanceof AuthPrincipal principal)) {
            return new Scope(true, null);
        }
        if (StringUtils.hasText(principal.tenantId())) {
            return new Scope(false, principal.tenantId().trim());
        }
        return new Scope(TenantConstants.SERVICE_ROLE.equals(principal.role()), null);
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
}
