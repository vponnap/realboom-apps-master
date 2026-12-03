package com.rider.onboardingservice.security;

import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

/**
 * Which organization's records the current caller may reach. A record carries the organization it was created in
 * ({@code tenantId}); a caller with an organization sees that organization's records, a backend {@code SERVICE} caller
 * with none (and work with no caller at all, such as a scheduled job or the public applicant endpoints) is not limited,
 * and a user whose session has no organization sees only records that have none. A record stored before organizations
 * (no {@code tenantId}) belongs to the default organization: only it (and callers with no organization or no limit) see
 * it, never another organization.
 */
public final class TenantAccess {

    private TenantAccess() {
    }

    /** What a caller is limited to: everything, one organization (plus unowned records), or unowned records only. */
    public record Scope(boolean unrestricted, String tenantId) {

        public boolean hasTenant() {
            return StringUtils.hasText(tenantId);
        }

        /** True when a record of {@code resourceTenantId} is within this scope. */
        public boolean allows(String resourceTenantId) {
            if (unrestricted) {
                return true;
            }
            if (!StringUtils.hasText(resourceTenantId)) {
                // An unowned (pre-organization) record belongs to the default organization: never shown to another one.
                return !hasTenant() || TenantAccessConstants.DEFAULT_TENANT_ID.equals(tenantId);
            }
            return hasTenant() && tenantId.equals(resourceTenantId);
        }
    }

    /** The scope of the caller of the current request. */
    public static Scope scope() {
        return scopeOf(currentPrincipal());
    }

    /** The scope of a given principal; a null principal (no caller) is not limited. */
    public static Scope scopeOf(AuthPrincipal principal) {
        if (principal == null) {
            return new Scope(true, null);
        }
        if (StringUtils.hasText(principal.tenantId())) {
            return new Scope(false, principal.tenantId().trim());
        }
        return new Scope(TenantAccessConstants.SERVICE_ROLE.equals(principal.role()), null);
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

    private static AuthPrincipal currentPrincipal() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        Object admin = attributes.getAttribute(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        if (admin instanceof AuthPrincipal principal) {
            return principal;
        }
        Object caller = attributes.getAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        return caller instanceof AuthPrincipal principal ? principal : null;
    }
}
