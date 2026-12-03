package com.rider.dispatchservice.driver.repository.jpa;

import com.rider.dispatchservice.security.TenantAccess;
import org.springframework.data.jpa.domain.Specification;

/**
 * Query predicate that limits rows to the organization of the current caller (see {@link TenantAccess}): the caller's
 * organization plus rows with none, only unowned rows for a user without an organization, and no restriction for a
 * backend caller or work without a caller.
 */
final class TenantSpecifications {

    private static final String TENANT_ATTRIBUTE = "tenantId";

    private TenantSpecifications() {
    }

    /** Rows the current caller may see. */
    static <T> Specification<T> visible() {
        TenantAccess.Scope scope = TenantAccess.scope();
        return (root, query, cb) -> {
            if (scope.unrestricted()) {
                return cb.conjunction();
            }
            if (scope.hasTenant()) {
                return cb.or(cb.equal(root.get(TENANT_ATTRIBUTE), scope.tenantId()), cb.isNull(root.get(TENANT_ATTRIBUTE)));
            }
            return cb.isNull(root.get(TENANT_ATTRIBUTE));
        };
    }

    /** Rows whose attribute equals the value. */
    static <T> Specification<T> attributeEquals(String attribute, Object value) {
        return (root, query, cb) -> cb.equal(root.get(attribute), value);
    }
}
