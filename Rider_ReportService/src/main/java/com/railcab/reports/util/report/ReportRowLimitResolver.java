package com.railcab.reports.util.report;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import org.apache.poi.ss.SpreadsheetVersion;

public final class ReportRowLimitResolver {

    private static final long DEFAULT_XLSX_CHUNK_ROW_LIMIT = 1000_000L;
    private static final long DEFAULT_XLSX_SHEET_ROW_LIMIT = SpreadsheetVersion.EXCEL2007.getMaxRows();
    private static final EnumHelper.XlsxOverflowMode DEFAULT_XLSX_OVERFLOW_MODE =
            EnumHelper.XlsxOverflowMode.MULTIPLE_FILES;

    private ReportRowLimitResolver() {
    }

    public static Long resolveMaxAllowedRows(ReportSpec spec, SystemConfiguration systemConfig) {
        if (spec == null || spec.getReportFormat() == null || systemConfig == null) {
            return null;
        }
        return switch (spec.getReportFormat()) {
            case PDF -> firstPositive(spec.getMaxAllowedRowCountForPdf(), systemConfig.getMaxAllowedRowCountForPdf());
            case XLSX -> firstPositive(spec.getMaxAllowedRowCountForXLSX(), systemConfig.getMaxAllowedRowCountForXLSX());
            default -> null;
        };
    }

    public static long resolveXlsxChunkRowLimit(ReportSpec spec, SystemConfiguration systemConfig) {
        return resolveXlsxFileRowLimit(spec, systemConfig);
    }

    public static long resolveXlsxFileRowLimit(ReportSpec spec, SystemConfiguration systemConfig) {
        Long resolved = firstPositive(
                spec != null ? spec.getXlsxRowsPerFileLimit() : null,
                systemConfig != null ? systemConfig.getXlsxRowsPerFileLimit() : null,
                spec != null ? spec.getMaxAllowedRowCountForXLSX() : null,
                systemConfig != null ? systemConfig.getMaxAllowedRowCountForXLSX() : null);
        return resolved != null ? resolved : DEFAULT_XLSX_CHUNK_ROW_LIMIT;
    }

    public static long resolveXlsxSheetRowLimit(ReportSpec spec, SystemConfiguration systemConfig) {
        Long resolved = firstPositive(
                spec != null ? spec.getXlsxRowsPerSheetLimit() : null,
                systemConfig != null ? systemConfig.getXlsxRowsPerSheetLimit() : null);
        long rowLimit = resolved != null ? resolved : DEFAULT_XLSX_SHEET_ROW_LIMIT;
        return Math.max(2L, Math.min(rowLimit, DEFAULT_XLSX_SHEET_ROW_LIMIT));
    }

    public static void applyResolvedXlsxSheetRowLimit(ReportSpec spec, SystemConfiguration systemConfig) {
        if (spec != null) {
            spec.setXlsxRowsPerSheetLimit(resolveXlsxSheetRowLimit(spec, systemConfig));
        }
    }

    public static EnumHelper.XlsxOverflowMode resolveXlsxOverflowMode(ReportSpec spec,
                                                                      SystemConfiguration systemConfig) {
        if (spec != null && spec.getXlsxOverflowMode() != null) {
            return spec.getXlsxOverflowMode();
        }
        if (systemConfig != null
                && systemConfig.getXlsxOverflowMode() != null
                && !systemConfig.getXlsxOverflowMode().isEmpty()) {
            if (systemConfig.getXlsxOverflowMode().contains(DEFAULT_XLSX_OVERFLOW_MODE)) {
                return DEFAULT_XLSX_OVERFLOW_MODE;
            }
            return systemConfig.getXlsxOverflowMode().get(0);
        }
        return DEFAULT_XLSX_OVERFLOW_MODE;
    }

    public static void validateOverrides(ReportSpec spec, SystemConfiguration systemConfig) {
        if (spec == null || systemConfig == null) {
            return;
        }
        java.util.List<EnumHelper.ReportFormatEnum> formats = ReportFormatExecutionExpander.resolveFormats(spec);
        if (formats.contains(EnumHelper.ReportFormatEnum.PDF)) {
            validateOverride(EnumHelper.ReportFormatEnum.PDF, spec.getMaxAllowedRowCountForPdf(),
                    systemConfig.getMaxAllowedRowCountForPdf());
        }
        if (formats.contains(EnumHelper.ReportFormatEnum.XLSX)) {
            validateXlsxOverflowMode(spec, systemConfig);
            validateOverride(EnumHelper.ReportFormatEnum.XLSX, spec.getMaxAllowedRowCountForXLSX(),
                    systemConfig.getMaxAllowedRowCountForXLSX());
            validateOverride(EnumHelper.ReportFormatEnum.XLSX, spec.getXlsxRowsPerFileLimit(),
                    systemConfig.getXlsxRowsPerFileLimit());
            validateOverride(EnumHelper.ReportFormatEnum.XLSX, spec.getXlsxRowsPerSheetLimit(),
                    systemConfig.getXlsxRowsPerSheetLimit());
            if (spec.getXlsxRowsPerSheetLimit() != null
                    && spec.getXlsxRowsPerSheetLimit() > DEFAULT_XLSX_SHEET_ROW_LIMIT) {
                throw new IllegalArgumentException("XLSX per-sheet row limit "
                        + spec.getXlsxRowsPerSheetLimit()
                        + " cannot be greater than Excel sheet limit "
                        + DEFAULT_XLSX_SHEET_ROW_LIMIT);
            }
        }
    }

    private static void validateXlsxOverflowMode(ReportSpec spec, SystemConfiguration systemConfig) {
        if (spec.getXlsxOverflowMode() == null
                || systemConfig.getXlsxOverflowMode() == null
                || systemConfig.getXlsxOverflowMode().isEmpty()) {
            return;
        }
        if (!systemConfig.getXlsxOverflowMode().contains(spec.getXlsxOverflowMode())) {
            throw new IllegalArgumentException("XLSX overflow mode " + spec.getXlsxOverflowMode()
                    + " is not enabled in system configuration");
        }
    }

    private static void validateOverride(EnumHelper.ReportFormatEnum format, Long reportLimit, Long systemLimit) {
        if (reportLimit == null) {
            return;
        }
        if (reportLimit <= 0) {
            throw new IllegalArgumentException(format + " row limit override must be greater than zero");
        }
        if (systemLimit != null && systemLimit > 0 && reportLimit > systemLimit) {
            throw new IllegalArgumentException(format + " row limit override " + reportLimit
                    + " cannot be greater than system limit " + systemLimit);
        }
    }

    private static Long firstPositive(Long... values) {
        if (values == null) {
            return null;
        }
        for (Long value : values) {
            if (value != null && value > 0) {
                return value;
            }
        }
        return null;
    }
}
