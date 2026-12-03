package com.railcab.train.persistence;

import com.railcab.train.security.TenantAccess;

import jakarta.persistence.criteria.CriteriaBuilder;
import jakarta.persistence.criteria.Predicate;
import jakarta.persistence.criteria.Root;

/** Criteria predicate that limits rows to those the current caller may read (see {@link TenantAccess}). */
public final class TenantSpecifications {

    private static final String TENANT_ATTRIBUTE = "tenantId";

    private TenantSpecifications() {
    }

    /** Everything for an unlimited caller; otherwise the caller's organization's rows plus rows with none. */
    public static Predicate visible(Root<?> root, CriteriaBuilder cb) {
        TenantAccess.Scope scope = TenantAccess.scope();
        if (scope.unrestricted()) {
            return cb.conjunction();
        }
        if (!scope.hasTenant()) {
            return cb.isNull(root.get(TENANT_ATTRIBUTE));
        }
        return cb.or(cb.isNull(root.get(TENANT_ATTRIBUTE)), cb.equal(root.get(TENANT_ATTRIBUTE), scope.tenantId()));
    }
}
