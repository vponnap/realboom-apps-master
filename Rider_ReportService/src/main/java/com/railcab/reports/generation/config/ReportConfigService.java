package com.railcab.reports.generation.config;

import com.railcab.reports.setup.reportsconfig.model.ReportsConfiguration;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

/**
 * Accesses report/system configuration and resolves report specs.
 */
public interface ReportConfigService {
    
    /**
     * Loads system configuration for a product.
     */
    SystemConfiguration fetchSystemConfig(String productName);

    /**
     * Loads report configuration for a product.
     */
    ReportsConfiguration loadConfig(String productName);

    /**
     * Loads a report spec by code and version.
     */
    ReportSpec loadSpec(String reportCode, Integer version,String productName);

    /**
     * Finds a report spec by output file name within a product.
     */
    ReportSpec loadSpecFromConfiguration(String productName, String outputFileName);
}

