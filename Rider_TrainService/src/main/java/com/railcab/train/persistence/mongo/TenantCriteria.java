package com.railcab.train.persistence.mongo;

import com.railcab.train.security.TenantAccess;

import org.springframework.data.mongodb.core.query.Criteria;

/** MongoDB counterpart of {@code TenantSpecifications}: documents the current caller may read. */
public final class TenantCriteria {

    /** Field of the booking collection (camel case); the snake-case collections use {@link #SNAKE_FIELD}. */
    public static final String CAMEL_FIELD = "tenantId";
    /** Field of the collections whose documents use snake-case field names. */
    public static final String SNAKE_FIELD = "tenant_id";

    private TenantCriteria() {
    }

    /** Matches everything for an unlimited caller; otherwise the caller's organization's documents plus those with none. */
    public static Criteria visible() {
        return visible(CAMEL_FIELD);
    }

    /** As {@link #visible()} for a collection whose tenant field is {@code field}. */
    public static Criteria visible(String field) {
        TenantAccess.Scope scope = TenantAccess.scope();
        if (scope.unrestricted()) {
            return new Criteria();
        }
        if (!scope.hasTenant()) {
            return Criteria.where(field).is(null);
        }
        return new Criteria().orOperator(Criteria.where(field).is(null), Criteria.where(field).is(scope.tenantId()));
    }

    /** {@code criteria} limited to the documents the current caller may read. */
    public static Criteria and(Criteria criteria) {
        return and(criteria, CAMEL_FIELD);
    }

    /** As {@link #and(Criteria)} for a collection whose tenant field is {@code field}. */
    public static Criteria and(Criteria criteria, String field) {
        Criteria visible = visible(field);
        if (visible.getCriteriaObject().isEmpty()) {
            return criteria;
        }
        return criteria.getCriteriaObject().isEmpty() ? visible : new Criteria().andOperator(criteria, visible);
    }
}
