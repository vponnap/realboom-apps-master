package com.railcab.config.persistence;

import com.railcab.config.security.TenantAccess;
import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/** Query predicate that limits rows to those the current caller may read (see {@link TenantAccess}). */
public final class TenantSpecifications {

    private TenantSpecifications() {
    }

    /** Own rows plus shared rows for an organization caller, shared rows only without one, everything when unrestricted. */
    public static Predicate visible(Root<?> root, CriteriaBuilder cb) {
        TenantAccess.Scope scope = TenantAccess.scope();
        if (scope.unrestricted()) {
            return cb.conjunction();
        }
        return forTenant(root, cb, scope.tenantId());
    }

    /** Shared rows plus the rows of {@code tenantId} (shared rows only when it is null). */
    public static Predicate forTenant(Root<?> root, CriteriaBuilder cb, String tenantId) {
        if (tenantId == null || tenantId.isBlank()) {
            return cb.isNull(root.get(PersistenceConstants.TENANT_ATTRIBUTE));
        }
        return cb.or(cb.isNull(root.get(PersistenceConstants.TENANT_ATTRIBUTE)), cb.equal(root.get(PersistenceConstants.TENANT_ATTRIBUTE), tenantId));
    }
}
