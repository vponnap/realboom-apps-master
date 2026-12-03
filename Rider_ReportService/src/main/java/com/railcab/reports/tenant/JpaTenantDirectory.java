package com.railcab.reports.tenant;

import java.util.List;

import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;


/**
 * {@link TenantDirectory} over the relational store: the distinct {@code owner_tenant_id} values of
 * {@code system_configuration}. A native query on a raw JDBC connection is used because Hibernate would otherwise insist
 * on a bound organization to open a session.
 */
@Component
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
public class JpaTenantDirectory implements TenantDirectory {

    private final javax.sql.DataSource dataSource;

    public JpaTenantDirectory(javax.sql.DataSource dataSource) {
        this.dataSource = dataSource;
    }

    @Override
    public List<String> listTenantIds() {
        return new org.springframework.jdbc.core.JdbcTemplate(dataSource).queryForList(
                "SELECT DISTINCT " + TenantConstants.COLUMN_OWNER_TENANT_ID + " FROM system_configuration WHERE "
                        + TenantConstants.COLUMN_OWNER_TENANT_ID + " IS NOT NULL", String.class);
    }
}
