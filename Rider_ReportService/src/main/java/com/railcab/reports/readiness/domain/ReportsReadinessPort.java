package com.railcab.reports.readiness.domain;

import java.util.Optional;

/**
 * Read-only queries behind the reports readiness facts. Every method takes the organization explicitly; the adapter
 * runs each query bound to exactly that organization, so another organization's setup is never counted. Nothing here
 * writes. In the reports module the {@code productName} of a setup record is the application code.
 */
public interface ReportsReadinessPort {

    /**
     * What the readiness checks need from a product's system configuration.
     *
     * @param databaseConnectionVerified the stored "database connection tested successfully" flag
     * @param cloudConnectionVerified    the stored "cloud storage connection tested successfully" flag
     * @param formatCount                number of report formats configured (CSV, XLSX, PDF)
     */
    record SystemConfigurationFacts(boolean databaseConnectionVerified, boolean cloudConnectionVerified,
            int formatCount) {
    }

    /** @return the organization's non-deleted system configuration of the product, if any */
    Optional<SystemConfigurationFacts> systemConfiguration(String tenantId, String productName);

    /** @return the number of custom field definitions in the organization's current (latest, non-deleted) set */
    int customFieldCount(String tenantId, String productName);

    /** @return the number of the organization's active, non-deleted templates (style or HTML) of the product */
    int activeTemplateCount(String tenantId, String productName);

    /** @return the number of report configurations in the organization's non-deleted configuration of the product */
    int reportConfigurationCount(String tenantId, String productName);
}
