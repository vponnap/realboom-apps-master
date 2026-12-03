package com.rider.admin.shared.security;

import com.rider.admin.shared.persistence.DocQuery;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.util.StringUtils;

/** Organization visibility of tenant-owned records: legacy unowned records belong to default. */
public final class TenantAccess {

    public static final String DEFAULT_TENANT_ID = "default";

    private TenantAccess() {
    }

    /** Null means unrestricted background/service work; empty means a user without an organization. */
    public static String tenantFilter(AuthContext auth) {
        if (auth == null) {
            return null;
        }
        if (StringUtils.hasText(auth.getTenantId())) {
            return auth.getTenantId();
        }
        boolean service = "SERVICE".equals(auth.getRole()) || "ROLE_SERVICE".equals(auth.getRole())
                || (auth.getRoles() != null && auth.getRoles().stream()
                .anyMatch(r -> "SERVICE".equals(r) || "ROLE_SERVICE".equals(r)));
        return service ? null : "";
    }

    public static String currentTenantFilter() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth == null ? null : auth.getPrincipal() instanceof AuthContext caller ? tenantFilter(caller) : "";
    }

    public static boolean allows(String tenantFilter, String resourceTenant) {
        if (tenantFilter == null) {
            return true;
        }
        if (!StringUtils.hasText(resourceTenant)) {
            return !StringUtils.hasText(tenantFilter) || DEFAULT_TENANT_ID.equals(tenantFilter);
        }
        return StringUtils.hasText(tenantFilter) && tenantFilter.equals(resourceTenant);
    }

    /** ANDs the organization rule onto the caller's query, before paging, counting, updating or deleting. */
    public static DocQuery filter(DocQuery query, String tenantFilter) {
        if (tenantFilter == null) {
            return query;
        }
        if (DEFAULT_TENANT_ID.equals(tenantFilter)) {
            return query.anyOf(q -> q.eq("tenantId", tenantFilter), q -> q.eq("tenantId", null), q -> q.eq("tenantId", ""));
        }
        if (!StringUtils.hasText(tenantFilter)) {
            return query.anyOf(q -> q.eq("tenantId", null), q -> q.eq("tenantId", ""));
        }
        return query.eq("tenantId", tenantFilter);
    }
}
