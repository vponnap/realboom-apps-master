package com.railcab.reports.generation.reportformats.xlsx.builder;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import com.railcab.reports.util.report.ReportRowFlattener;
import org.apache.poi.ss.SpreadsheetVersion;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.ss.util.WorkbookUtil;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.security.AESUtil;
import com.railcab.reports.util.file.FileWriterUtilHelper;

import lombok.extern.slf4j.Slf4j;

/**
 * XlsxGeneralBuilder is responsible for generating the "General Report" Excel
 * sheet for reports of type {@link ReportTypeEnum#GENERAL}.
 */
@Component
@Slf4j
public class XlsxGeneralBuilder {

    private static AESUtil aes;
    private static final int XLSX_MAX_ROWS_PER_SHEET = SpreadsheetVersion.EXCEL2007.getMaxRows();
    private static final int TRAILER_SPACING_ROWS = 2;
    private static final int TRAILER_SUMMARY_ROWS = 3;

    private XlsxGeneralBuilder(AESUtil aes) {
        XlsxGeneralBuilder.aes = aes;
    }

    private static boolean safeHasNext(Iterator<?> it) {
        try {
            return it.hasNext();
        } catch (Exception e) {
            log.error(ReportsConstants.LOG_CURSOR_DROPPED, e.getMessage());
            return false;
        }
    }

    public static void buildGeneralSheetStreaming(
        SXSSFWorkbook wb,
        XlsxStyleBundle styles,
        TemplateConfig cfg,
        ReportSpec spec,
        Iterator<Map<String, Object>> docs,
        String aesKey) {

        log.info(ReportsConstants.LOG_GENERAL_XLSX_START);

        String baseSheetName =
            (spec.getOutputFileName() != null && !spec.getOutputFileName().isBlank())
                ? spec.getOutputFileName()
                : (cfg.getSheetName() != null
                ? cfg.getSheetName()
                : ReportsConstants.DEFAULT_GENERAL_REPORT_SHEET);

        Sheet sheet = createSheet(wb, baseSheetName, 1);

        SheetWriteContext context = new SheetWriteContext(
            sheet,
            0,
            1,
            baseSheetName,
            resolveSheetRowLimit(spec));

        final List<String> headers = FileWriterUtilHelper.resolveHeaders(spec);
        final List<String> dataKeys = FileWriterUtilHelper.resolveDataKeys(spec);
        final String[] keys = dataKeys.toArray(new String[0]);
        final int colCount = keys.length;

        log.info(ReportsConstants.LOG_HEADERS_KEYS_RESOLVED,
            headers.size(),
            dataKeys.size());

        final Set<String> sensitiveFields =
            spec.getSensitiveColumns() != null
                ? new HashSet<>(spec.getSensitiveColumns())
                : Set.of();

        final String amountField = spec.getAmountFieldName();
        final int amountIndex =
            amountField != null ? dataKeys.indexOf(amountField) : -1;

        context.rowIndex = XlsxSummaryMetaWriter.writeSummaryXlsx(
            context.sheet,
            context.rowIndex,
            styles,
            spec);

        /* ---------------- HEADER ---------------- */
        writeHeaderRow(
            context.sheet,
            context.rowIndex++,
            headers,
            styles);

        long totalCount = 0L;
        BigDecimal[] totalAmountHolder = new BigDecimal[]{BigDecimal.ZERO};

        /* ---------------- DATA (BATCHED) ---------------- */
        final int XLSX_BATCH_SIZE = 400;
        final List<Map<String, Object>> batch =
            new ArrayList<>(XLSX_BATCH_SIZE);

        while (safeHasNext(docs)) {
            batch.add(ReportRowFlattener.flattenRow(docs.next(), "_"));

            if (batch.size() == XLSX_BATCH_SIZE) {
                writeXlsxBatch(
                    wb,
                    context,
                    batch,
                    keys,
                    colCount,
                    headers,
                    styles,
                    amountField,
                    totalAmountHolder);

                totalCount += batch.size();
                batch.clear();
            }
        }

        if (!batch.isEmpty()) {
            writeXlsxBatch(
                wb,
                context,
                batch,
                keys,
                colCount,
                headers,
                styles,
                amountField,
                totalAmountHolder);

            totalCount += batch.size();
        }

        /* ---------------- TRAILER SUMMARY ---------------- */
        ensureRowsAvailable(
            wb,
            context,
            TRAILER_SPACING_ROWS + TRAILER_SUMMARY_ROWS,
            headers,
            styles,
            false);

        context.rowIndex += TRAILER_SPACING_ROWS;

        context.rowIndex = XlsxSummaryMetaWriter.writeTrailerSummary(
            context.sheet,
            context.rowIndex,
            styles,
            spec,
            totalCount,
            totalAmountHolder[0]);

        log.info(ReportsConstants.LOG_GENERAL_XLSX_END);
    }
    private static void writeXlsxBatch(SXSSFWorkbook wb, SheetWriteContext context, List<Map<String, Object>> batch,
                                       String[] keys, int colCount, List<String> headers, XlsxStyleBundle styles,
                                       String amountField, BigDecimal[] totalAmountHolder) {
        for (Map<String, Object> record : batch) {
            ensureRowsAvailable(wb, context, 1, headers, styles, true);
            Row row = context.sheet.createRow(context.rowIndex++);
            int cellIndex = 0;

            Object amountVal = amountField != null ? record.get(amountField) : null;
            BigDecimal amount = null;
            if (amountVal != null) {
                try {
                    if (amountVal instanceof Number) {
                        amount = BigDecimal.valueOf(((Number) amountVal).doubleValue());
                    } else {
                        String s = amountVal.toString().replaceAll("[^0-9.]", "");
                        if (!s.isEmpty()) {
                            amount = new BigDecimal(s);
                        }
                    }
                } catch (Exception ignore) {
                }
            }

            for (int i = 0; i < colCount; i++) {
                Object val = record.get(keys[i]);
                boolean isAmountColumn = amountField != null && keys[i].equalsIgnoreCase(amountField);
                if (isAmountColumn && amount != null) {
                    val = amount;
                }
                Object v = val;
                if (v instanceof java.util.Date) {
                    java.time.LocalDateTime ldt = ((java.util.Date) v)
                            .toInstant()
                            .atZone(java.time.ZoneId.systemDefault())
                            .toLocalDateTime();
                    if (ldt.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)) {
                        v = ldt.toLocalDate().toString();
                    } else {
                        v = ldt.format(java.time.format.DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
                    }
                } else if (v instanceof java.time.LocalDate) {
                    v = v.toString();
                } else if (v instanceof java.time.LocalDateTime) {
                    java.time.LocalDateTime ldt = (java.time.LocalDateTime) v;
                    if (ldt.toLocalTime().equals(java.time.LocalTime.MIDNIGHT)) {
                        v = ldt.toLocalDate().toString();
                    } else {
                        v = ldt.format(java.time.format.DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
                    }
                }
                FileWriterUtilHelper.writeCell(row, cellIndex++, v, styles, isAmountColumn);
            }
            if (amount != null) {
                totalAmountHolder[0] = totalAmountHolder[0].add(amount);
            }
        }
    }

    private static void ensureRowsAvailable(SXSSFWorkbook wb, SheetWriteContext context, int rowsNeeded,
                                            List<String> headers, XlsxStyleBundle styles, boolean includeHeader) {
        if (context.rowIndex + rowsNeeded <= context.maxRowsPerSheet) {
            return;
        }
        context.sheetNumber++;
        context.sheet = createSheet(wb, context.baseSheetName, context.sheetNumber);
        context.rowIndex = 0;
        if (includeHeader) {
            writeHeaderRow(context.sheet, context.rowIndex++, headers, styles);
        }
    }

//    private static Sheet createSheet(SXSSFWorkbook wb, String baseSheetName, int sheetNumber) {
//        String safeBaseName = (baseSheetName == null || baseSheetName.isBlank())
//            ? ReportsConstants.DEFAULT_GENERAL_REPORT_SHEET
//            : baseSheetName;
//        String date = java.time.LocalDate.now()
//            .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));
//
//        String suffix = sheetNumber == 1 ? "" : "_" + sheetNumber;
//        String sheetName = safeBaseName + "_" + date + suffix;
//        if (sheetName.length() > 31) {
//            sheetName = sheetName.substring(0, 31);
//        }
//
//        return wb.createSheet(
//            WorkbookUtil.createSafeSheetName(sheetName));
//    }
private static Sheet createSheet(SXSSFWorkbook wb, String baseSheetName, int sheetNumber) {
    String safeBaseName = (baseSheetName == null || baseSheetName.isBlank())
        ? ReportsConstants.DEFAULT_GENERAL_REPORT_SHEET
        : baseSheetName;
    String date = java.time.LocalDate.now()
        .format(java.time.format.DateTimeFormatter.ofPattern("yyyyMMdd"));

    String suffix = sheetNumber == 1 ? "" : "_" + sheetNumber;
    String dateAndSuffix = "_" + date + suffix;

    // Reserve space for the date+suffix (which must never be truncated),
    // then shrink the base name to fit within Excel's 31-char sheet name limit.
    int maxBaseLength = 31 - dateAndSuffix.length();
    if (maxBaseLength < 1) {
        // extreme edge case: suffix itself is too long; fall back to a short base
        maxBaseLength = 1;
    }
    String truncatedBase = safeBaseName.length() > maxBaseLength
        ? safeBaseName.substring(0, maxBaseLength)
        : safeBaseName;

    String sheetName = truncatedBase + dateAndSuffix;
    // Safety net in case dateAndSuffix itself is unexpectedly long
    if (sheetName.length() > 31) {
        sheetName = sheetName.substring(0, 31);
    }

    return wb.createSheet(
        WorkbookUtil.createSafeSheetName(sheetName));
}

    private static void writeHeaderRow(Sheet sheet, int rowIndex, List<String> headers, XlsxStyleBundle styles) {
        Row headerRow = sheet.createRow(rowIndex);
        for (int i = 0; i < headers.size(); i++) {
            Cell cell = headerRow.createCell(i);
            cell.setCellValue(headers.get(i));
            cell.setCellStyle(styles.header());
        }
    }

    private static class SheetWriteContext {
        private Sheet sheet;
        private int rowIndex;
        private int sheetNumber;
        private final String baseSheetName;
        private final int maxRowsPerSheet;

        private SheetWriteContext(Sheet sheet, int rowIndex, int sheetNumber, String baseSheetName,
                                  int maxRowsPerSheet) {
            this.sheet = sheet;
            this.rowIndex = rowIndex;
            this.sheetNumber = sheetNumber;
            this.baseSheetName = baseSheetName;
            this.maxRowsPerSheet = maxRowsPerSheet;
        }
    }

    private static int resolveSheetRowLimit(ReportSpec spec) {
        Long configuredLimit = spec != null ? spec.getXlsxRowsPerSheetLimit() : null;
        if (configuredLimit == null || configuredLimit <= 0) {
            return XLSX_MAX_ROWS_PER_SHEET;
        }
        return (int) Math.max(2L, Math.min(configuredLimit, (long) XLSX_MAX_ROWS_PER_SHEET));
    }

}
