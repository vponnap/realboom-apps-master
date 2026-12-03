package com.rider.customerservice.security;

import org.springframework.data.jpa.domain.Specification;

/**
 * Spring Data {@link Specification} form of {@link TenantAccess}: limits a query to the rows the current caller may
 * reach (its organization's plus unowned legacy rows; only unowned rows for a user without an organization; everything
 * for an unrestricted backend caller). The entity must have a {@code tenantId} attribute.
 */
public final class TenantSpecifications {

    private static final String TENANT_ATTRIBUTE = "tenantId";

    private TenantSpecifications() {
    }

    /** Rows visible to the current caller. */
    public static <T> Specification<T> visibleToCaller() {
        TenantAccess.Scope scope = TenantAccess.scope();
        return (root, query, cb) -> {
            if (scope.unrestricted()) {
                return cb.conjunction();
            }
            if (scope.hasTenant()) {
                return cb.or(cb.isNull(root.get(TENANT_ATTRIBUTE)), cb.equal(root.get(TENANT_ATTRIBUTE), scope.tenantId()));
            }
            return cb.isNull(root.get(TENANT_ATTRIBUTE));
        };
    }
}
