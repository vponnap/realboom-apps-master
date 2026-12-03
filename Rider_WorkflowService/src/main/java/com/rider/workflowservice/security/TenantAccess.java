package com.rider.workflowservice.security;

/**
 * Which organization's records a caller may reach. A record carries the organization it was created in (nullable
 * {@code tenantId}; in the engine it is the {@code organizationId} process variable). The rules:
 * <ul>
 *   <li>a caller with an organization sees that organization's records plus records with none (legacy);</li>
 *   <li>a backend service with no organization, and work with no caller at all (schedulers, async callbacks), is
 *       not limited and stores null;</li>
 *   <li>a person whose session has no organization sees only records with none.</li>
 * </ul>
 * Another organization's record is reported as not found by the callers of {@link #canSee}.
 */
public final class TenantAccess {

    private TenantAccess() {
    }

    /** What a caller is limited to: everything, one organization (plus unowned records), or unowned records only. */
    public record Scope(boolean unrestricted, String tenantId) {

        /** True when the scope names an organization. */
        public boolean hasTenant() {
            return tenantId != null && !tenantId.isBlank();
        }

        /** True when a record of {@code resourceTenantId} is within this scope. */
        public boolean allows(String resourceTenantId) {
            return unrestricted || resourceTenantId == null || resourceTenantId.isBlank()
                    || (hasTenant() && tenantId.equals(resourceTenantId.trim()));
        }
    }

    /** The scope of a principal; a null principal (no caller) is not limited. */
    public static Scope scopeOf(AuthPrincipal principal) {
        if (principal == null) {
            return new Scope(true, null);
        }
        if (principal.tenantId() != null && !principal.tenantId().isBlank()) {
            return new Scope(false, principal.tenantId().trim());
        }
        return new Scope(principal.isService(), null);
    }

    /** The organization to store on a new record made by {@code principal}: theirs, or null when they have none. */
    public static String stamp(AuthPrincipal principal) {
        Scope scope = scopeOf(principal);
        return scope.hasTenant() ? scope.tenantId() : null;
    }

    /**
     * The organization for a new record when the request may also name one. A caller with an organization always gets
     * their own; a backend service (or no caller) may name it; an ordinary user without an organization cannot, so the
     * value they sent is dropped.
     */
    public static String resolve(AuthPrincipal principal, String requested) {
        String own = stamp(principal);
        if (own != null) {
            return own;
        }
        boolean mayName = principal == null || principal.isService();
        return mayName && requested != null && !requested.isBlank() ? requested.trim() : null;
    }

    /** True when {@code principal} may reach a record of the given organization. */
    public static boolean canSee(AuthPrincipal principal, String resourceTenantId) {
        return scopeOf(principal).allows(resourceTenantId);
    }
}
