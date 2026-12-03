package com.railcab.reports.util.report;

import com.railcab.reports.constants.ReportsConstants;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;

/**
 * Resolves MIME types for report formats.
 */
@Component
public class ReportContentTypeResolver {

    /**
     * Resolves MIME type for report format.
     */
    public String resolveContentType(ReportFormatEnum format) {
        return switch (format) {
        case CSV -> ReportsConstants.CONTENT_TYPE_TEXT_CSV;
        case XLSX -> ReportsConstants.CONTENT_TYPE_XLSX;
        case PDF -> ReportsConstants.CONTENT_TYPE_PDF;
        };
    }
}

