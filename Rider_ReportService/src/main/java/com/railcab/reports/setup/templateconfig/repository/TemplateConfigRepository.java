package com.railcab.reports.setup.templateconfig.repository;

import java.util.List;
import java.util.Optional;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

/**
 * Store-agnostic port for {@link TemplateConfig} persistence. Implemented by
 * {@code TemplateConfigMongoRepositoryAdapter} (default) or
 * {@code TemplateConfigJpaRepositoryAdapter}, selected by
 * {@code railcab.reports.persistence.type} (mongo | jpa).
 *
 * <p>{@code update} and {@code updateWithSync} both persist a full replace; they differ only in
 * whether the change is also pushed to the search service, matching the two distinct call-site
 * behaviors already present before this port existed (TemplateConfigServiceImpl's raw update vs.
 * SystemConfigurationHelperServiceImpl's search-synced update).
 */
public interface TemplateConfigRepository {

    TemplateConfig create(TemplateConfig template);

    TemplateConfig update(TemplateConfig template);

    TemplateConfig updateWithSync(TemplateConfig template);

    Optional<TemplateConfig> findById(String id);

    Optional<TemplateConfig> findByIdNotDeleted(String id);

    List<TemplateConfig> findAllNotDeleted();

    Optional<TemplateConfig> findByProductNameTemplateNameReportFormatNotDeleted(String productName,
            String templateName, ReportFormatEnum reportFormat);

    /**
     * The product's default template for a format: a non-deleted STYLE template. HTML templates (which share the PDF
     * format) are never returned, so the system-configuration defaults never overwrite or delete an HTML template.
     */
    Optional<TemplateConfig> findByProductNameAndReportFormatNotDeleted(String productName, ReportFormatEnum reportFormat);

    List<TemplateConfig> findByProductNameActiveNotDeleted(String productName);

    Optional<TemplateConfig> findByTemplateCode(String templateCode);

    Optional<TemplateConfig> findByTemplateCodeNotDeleted(String templateCode);
}
