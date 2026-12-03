package com.railcab.reports.generation.data;

import com.railcab.reports.dto.CommonResponseObject;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.report.UnifiedDataIterator;

/**
 * Fetches report data from the configured data source.
 */
public interface ReportDataService {
    /**
     * Fetches report data from the configured data source.
     */
    UnifiedDataIterator fetchReportData(SystemConfiguration config, ReportSpec spec,String merchantId);

    CommonResponseObject retrieveRowCount(SystemConfiguration config, ReportSpec spec, String merchantId);

    CommonResponseObject rowDataValidation(SystemConfiguration config, ReportSpec spec, String merchantId);
}
