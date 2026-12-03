package com.railcab.reports.readiness.adapter.out;

import java.util.Collection;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.railcab.reports.readiness.domain.ReportsReadinessPort;
import com.railcab.reports.setup.customfield.repository.CustomFieldConfigRepository;
import com.railcab.reports.setup.reportsconfig.repository.ReportsConfigurationRepository;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.systemconfig.repository.SystemConfigurationRepository;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.tenant.TenantContext;

/**
 * {@link ReportsReadinessPort} over the existing store-agnostic setup repositories, so it works in both persistence
 * modes (Mongo and JPA). Each query runs with {@link TenantContext} bound to the requested organization: the tenant
 * scoped Mongo template and the Hibernate tenant filter then narrow every read to that organization's own records
 * ({@code ownerTenantId} / {@code owner_tenant_id}), so another organization's setup is never seen. Reads only; the
 * previous binding of the calling thread is restored after each query.
 */
@Component
public class SetupRepositoriesReadinessAdapter implements ReportsReadinessPort {

    private final SystemConfigurationRepository systemConfigurations;
    private final CustomFieldConfigRepository customFields;
    private final TemplateConfigRepository templates;
    private final ReportsConfigurationRepository reportConfigurations;

    public SetupRepositoriesReadinessAdapter(SystemConfigurationRepository systemConfigurations,
            CustomFieldConfigRepository customFields, TemplateConfigRepository templates,
            ReportsConfigurationRepository reportConfigurations) {
        this.systemConfigurations = systemConfigurations;
        this.customFields = customFields;
        this.templates = templates;
        this.reportConfigurations = reportConfigurations;
    }

    @Override
    public Optional<SystemConfigurationFacts> systemConfiguration(String tenantId, String productName) {
        return TenantContext.callAs(tenantId, () -> systemConfigurations.findByProductNameNotDeleted(productName)
                .map(SetupRepositoriesReadinessAdapter::facts));
    }

    @Override
    public int customFieldCount(String tenantId, String productName) {
        return TenantContext.callAs(tenantId, () -> customFields.findByProductNameActiveLatest(productName)
                .map(config -> size(config.getCustomFieldConfigData())).orElse(0));
    }

    @Override
    public int activeTemplateCount(String tenantId, String productName) {
        return TenantContext.callAs(tenantId, () -> size(templates.findByProductNameActiveNotDeleted(productName)));
    }

    @Override
    public int reportConfigurationCount(String tenantId, String productName) {
        return TenantContext.callAs(tenantId, () -> reportConfigurations.findByProductNameActive(productName)
                .map(config -> size(config.getReportSpecifications())).orElse(0));
    }

    private static SystemConfigurationFacts facts(SystemConfiguration config) {
        return new SystemConfigurationFacts(config.isDatabaseConnectionVerified(), config.isCloudConnectionVerified(),
                size(config.getReportFormat()));
    }

    private static int size(Collection<?> values) {
        return values == null ? 0 : values.size();
    }
}
