package com.railcab.reports.tenant.jpa;

import org.hibernate.context.spi.CurrentTenantIdentifierResolver;

import com.railcab.reports.tenant.TenantContext;

/**
 * Tells Hibernate which organization the current thread works for, so the {@code @TenantId} column
 * ({@code owner_tenant_id}) of every entity is filtered on every query and stamped on every insert.
 *
 * <p>Fail closed: with no organization bound a session sees the placeholder {@link #NO_TENANT}, which owns no rows,
 * and {@link TenantAwareJpaTransactionManager} refuses to begin any transaction, so nothing is read or written for a
 * default organization.
 */
public class ReportsTenantIdentifierResolver implements CurrentTenantIdentifierResolver<String> {

    /** Placeholder used while no organization is bound (Spring Data opens a session at start-up to read metadata). */
    public static final String NO_TENANT = "__no_organization__";

    @Override
    public String resolveCurrentTenantIdentifier() {
        return TenantContext.currentTenantId().orElse(NO_TENANT);
    }

    @Override
    public boolean validateExistingCurrentSessions() {
        return false;
    }
}
