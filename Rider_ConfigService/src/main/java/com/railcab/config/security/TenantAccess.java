package com.railcab.config.security;

import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;
import org.springframework.web.context.request.RequestContextHolder;

import java.util.Objects;

/**
 * Which organization's data the current caller may reach. Configuration and content rows carry a nullable
 * {@code tenantId}: no organization means the row is shared by every organization.
 *
 * <ul>
 * <li>A caller with an organization reads its own rows plus the shared rows (its own row wins where both exist, see
 * the resolvers) and never another organization's.</li>
 * <li>A user whose session has no organization (a platform admin) and an anonymous public caller read the shared
 * rows only.</li>
 * <li>A backend {@code SERVICE} caller with no organization, and work with no caller at all (the scheduled activation
 * job), is not limited.</li>
 * <li>Writes: a caller with an organization may change only its own rows; a shared row may be changed only by a caller
 * without an organization.</li>
 * </ul>
 */
public final class TenantAccess {

    private TenantAccess() {
    }

    /** What the current caller is limited to. */
    public record Scope(boolean unrestricted, String tenantId) {

        public boolean hasTenant() {
            return StringUtils.hasText(tenantId);
        }

        /** True when a row of {@code rowTenantId} may be read within this scope. */
        public boolean allows(String rowTenantId) {
            return unrestricted || !StringUtils.hasText(rowTenantId) || (hasTenant() && tenantId.equals(rowTenantId));
        }
    }

    public static Scope scope() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getPrincipal() instanceof AuthPrincipal principal) {
            if (StringUtils.hasText(principal.tenantId())) {
                return new Scope(false, principal.tenantId().trim());
            }
            return new Scope(principal.service(), null);
        }
        // No authenticated principal: an anonymous HTTP caller sees shared rows only; work outside a request
        // (the scheduled activation job) is not limited.
        return RequestContextHolder.getRequestAttributes() != null ? new Scope(false, null) : new Scope(true, null);
    }

    /** The organization to store on a new row: the caller's, or null when the caller has none. */
    public static String stamp() {
        Scope scope = scope();
        return scope.hasTenant() ? scope.tenantId() : null;
    }

    /** True when the caller may read a row of the given organization (null = shared). */
    public static boolean canRead(String rowTenantId) {
        return scope().allows(rowTenantId);
    }

    /** True when the caller may change a row: its own organization's, or a shared row when it has no organization. */
    public static boolean canWrite(String rowTenantId) {
        return Objects.equals(stamp(), StringUtils.hasText(rowTenantId) ? rowTenantId : null);
    }
}
