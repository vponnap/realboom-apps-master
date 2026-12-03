package com.railcab.reports.tenant.jpa;

import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.transaction.TransactionDefinition;

import com.railcab.reports.tenant.TenantContext;

import jakarta.persistence.EntityManagerFactory;

/**
 * JPA transaction manager that refuses to start any transaction (read or write) while no organization is bound.
 * Every Spring Data repository call and every {@code @Transactional} adapter method runs inside such a transaction, so
 * code that forgot to bind the organization fails with {@link com.railcab.reports.tenant.TenantRequiredException}
 * instead of reading or writing under the bootstrap placeholder organization (see
 * {@link ReportsTenantIdentifierResolver}).
 */
public class TenantAwareJpaTransactionManager extends JpaTransactionManager {

    private static final long serialVersionUID = 1L;

    public TenantAwareJpaTransactionManager(EntityManagerFactory entityManagerFactory) {
        super(entityManagerFactory);
    }

    @Override
    protected void doBegin(Object transaction, TransactionDefinition definition) {
        TenantContext.requireTenantId();
        super.doBegin(transaction, definition);
    }
}
