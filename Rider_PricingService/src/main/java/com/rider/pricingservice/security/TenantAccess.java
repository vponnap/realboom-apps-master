package com.rider.pricingservice.security;

import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestAttributes;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Objects;

/**
 * Which organization's records the current caller may reach.
 *
 * <p><b>Operational data</b> (promo redemptions): a record carries the organization it was created in; a caller with an
 * organization sees that organization's records plus unowned (legacy) ones, a backend {@code SERVICE} caller with none
 * (and work with no caller, such as a job) is not limited, and a user whose session has no organization sees only
 * unowned records. See {@link Scope#allows(String)}.
 *
 * <p><b>Catalog data</b> (fare configs, promos, geo zones): a row with no organization is shared. A caller reads its own
 * organization's rows plus shared rows (own first, see the repositories), never another organization's. A caller with an
 * organization may change only its own rows; a shared row may be changed only by a caller without an organization.
 */
public final class TenantAccess {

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
        AuthPrincipal principal = currentPrincipal();
        if (principal == null) {
            return new Scope(true, null);
        }
        if (StringUtils.hasText(principal.tenantId())) {
            return new Scope(false, principal.tenantId().trim());
        }
        return new Scope(principal.isService(), null);
    }

    /** The organization to store on a new record: the caller's, or null when the caller has none. */
    public static String stamp() {
        Scope scope = scope();
        return scope.hasTenant() ? scope.tenantId() : null;
    }

    /** True when the current caller may reach an operational record of the given organization. */
    public static boolean canSee(String resourceTenantId) {
        return scope().allows(resourceTenantId);
    }

    /** True when the caller may read a catalog row: shared, its own, or any when the caller is an unlimited service. */
    public static boolean canReadCatalog(String rowTenantId) {
        return scope().allows(rowTenantId);
    }

    /**
     * True when the caller may change a catalog row: an organization caller only its own rows, a caller without an
     * organization only shared rows.
     */
    public static boolean canWriteCatalog(String rowTenantId) {
        return Objects.equals(stamp(), StringUtils.hasText(rowTenantId) ? rowTenantId : null);
    }

    private static AuthPrincipal currentPrincipal() {
        RequestAttributes attributes = RequestContextHolder.getRequestAttributes();
        if (attributes == null) {
            return null;
        }
        Object value = attributes.getAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE, RequestAttributes.SCOPE_REQUEST);
        return value instanceof AuthPrincipal principal ? principal : null;
    }
}
