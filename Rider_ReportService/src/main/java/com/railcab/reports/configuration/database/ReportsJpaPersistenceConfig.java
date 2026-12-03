package com.railcab.reports.configuration.database;

import java.util.Map;

import javax.sql.DataSource;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.jpa.repository.config.EnableJpaRepositories;
import org.springframework.orm.hibernate5.HibernateExceptionTranslator;
import org.springframework.orm.jpa.JpaTransactionManager;
import org.springframework.orm.jpa.JpaVendorAdapter;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.annotation.EnableTransactionManagement;

import com.zaxxer.hikari.HikariDataSource;

/**
 * Wires JPA against a relational store only when explicitly selected
 * (railcab.reports.persistence.type=jpa). Deliberately NOT relying on Spring Boot's default
 * DataSource/JPA autoconfiguration -- ReportsApplication excludes DataSourceAutoConfiguration/
 * HibernateJpaAutoConfiguration unconditionally, so the default MongoDB deployment never needs
 * a reachable relational database just because the drivers are on the classpath.
 *
 * <p>Vendor-agnostic by construction: no driver class name and no Hibernate dialect are set
 * here -- both are resolved at connect time (driver from the JDBC URL scheme, dialect from JDBC
 * connection metadata), so pointing spring.datasource.url at jdbc:mysql://... or
 * jdbc:postgresql://... is the only thing that decides which vendor is actually used.
 *
 * <p>As additional entities move to this pattern, add their Spring Data repository package to
 * {@code basePackages} below.
 */
@Configuration
@EnableTransactionManagement
@ConditionalOnProperty(prefix = "railcab.reports.persistence", name = "type", havingValue = "jpa")
@EnableJpaRepositories(basePackages = {
        "com.railcab.reports.setup.reportsconfig.repository.jpa",
        "com.railcab.reports.setup.systemconfig.repository.jpa",
        "com.railcab.reports.setup.customfield.repository.jpa",
        "com.railcab.reports.setup.templateconfig.repository.jpa",
        "com.railcab.reports.setup.merchant.repository.jpa",
        "com.railcab.reports.setup.audit.repository.jpa",
        "com.railcab.reports.generation.storage.file.repository.jpa",
        "com.railcab.reports.notification.repository.jpa",
        "com.railcab.reports.generation.manual.queue.repository.jpa",
        "com.railcab.reports.generation.metadata.repository.jpa",
        "com.railcab.reports.execution.queue.repository.jpa",
})
public class ReportsJpaPersistenceConfig {

    @Bean
    public DataSource dataSource(
            @Value("${spring.datasource.url}") String url,
            @Value("${spring.datasource.username}") String username,
            @Value("${spring.datasource.password:}") String password,
            @Value("${spring.datasource.hikari.maximum-pool-size:20}") int maximumPoolSize,
            @Value("${spring.datasource.hikari.minimum-idle:5}") int minimumIdle,
            @Value("${spring.datasource.hikari.connection-timeout:10000}") long connectionTimeoutMs) {
        HikariDataSource dataSource = new HikariDataSource();
        dataSource.setJdbcUrl(url);
        dataSource.setUsername(username);
        dataSource.setPassword(password);
        dataSource.setMaximumPoolSize(maximumPoolSize);
        dataSource.setMinimumIdle(minimumIdle);
        dataSource.setConnectionTimeout(connectionTimeoutMs);
        return dataSource;
    }

    @Bean
    public LocalContainerEntityManagerFactoryBean entityManagerFactory(DataSource dataSource,
            @Value("${spring.jpa.hibernate.ddl-auto:validate}") String ddlAuto) {
        LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan(
                "com.railcab.reports.setup.reportsconfig.persistence.jpa",
                "com.railcab.reports.setup.systemconfig.persistence.jpa",
                "com.railcab.reports.setup.customfield.persistence.jpa",
                "com.railcab.reports.setup.templateconfig.persistence.jpa",
                "com.railcab.reports.setup.merchant.persistence.jpa",
                "com.railcab.reports.setup.audit.persistence.jpa",
                "com.railcab.reports.generation.storage.file.persistence.jpa",
                "com.railcab.reports.notification.persistence.jpa",
                "com.railcab.reports.generation.manual.queue.persistence.jpa",
                "com.railcab.reports.generation.metadata.persistence.jpa",
                "com.railcab.reports.execution.queue.persistence.jpa"
        );
        JpaVendorAdapter vendorAdapter = new HibernateJpaVendorAdapter();
        factory.setJpaVendorAdapter(vendorAdapter);
        // The schema is owned by Flyway; Hibernate only validates it (spring.jpa.hibernate.ddl-auto=validate).
        // tenant_identifier_resolver enables the @TenantId discriminator column on every entity (organization isolation).
        factory.setJpaPropertyMap(Map.of(
                "hibernate.hbm2ddl.auto", ddlAuto,
                "hibernate.physical_naming_strategy", "org.hibernate.boot.model.naming.CamelCaseToUnderscoresNamingStrategy",
                "hibernate.type.json_format_mapper", com.railcab.reports.persistence.jpa.ReportsJsonFormatMapper.create(),
                "hibernate.tenant_identifier_resolver", new com.railcab.reports.tenant.jpa.ReportsTenantIdentifierResolver()));
        return factory;
    }

    @Bean
    public PlatformTransactionManager transactionManager(LocalContainerEntityManagerFactoryBean entityManagerFactory) {
        return new com.railcab.reports.tenant.jpa.TenantAwareJpaTransactionManager(entityManagerFactory.getObject());
    }

    @Bean
    public HibernateExceptionTranslator hibernateExceptionTranslator() {
        return new HibernateExceptionTranslator();
    }
}
