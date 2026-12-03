package com.railcab.reports.setup.reportsconfig.dto;

import java.util.List;

import com.fasterxml.jackson.annotation.JsonInclude;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;

@JsonInclude(JsonInclude.Include.NON_NULL)
public record ReportFormatInfoDTO(String productName, List<ReportFormatEnum> reportFormat,
                                  List<ReportTypeEnum> reportType, Integer maxAllowedHeaderCountForPdf,
                                  Long maxAllowedRowCountForPdf,
                                  Integer maxAllowedHeaderCountForXlsx, Long maxAllowedRowCountForXlsx,
                                  Long xlsxRowsPerFileLimit, Long xlsxRowsPerSheetLimit,
                                  List<XlsxOverflowMode> xlsxOverflowMode){
}
