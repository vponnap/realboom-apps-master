package com.railcab.reports.generation.reportformats.xlsx.builder;

import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Locale;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;

/**
 * XlsxSummaryMetaWriter is responsible for rendering the metadata block that
 * appears at the top of Excel reports when
 * {@link TemplateConfig#isShowSummary()} is enabled.
 */
@Component
public class XlsxSummaryMetaWriter {

    public static int writeSummaryMeta(Sheet sheet, int r, ReportSpec spec, long totalCount, BigDecimal totalAmount) {

        if (spec == null) return r;

        DateTimeFormatter dmy = DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY);

        LocalDate today = LocalDate.now();
        ReportFrequencyEnum frequency = spec.getReportFrequency();
        ReportTypeEnum reportType = spec.getReportType();

        r = writeRow(sheet, r, ReportsConstants.LABEL_REPORT_NAME, nonNull(spec.getOutputFileName()));
        r = writeRow(sheet, r, ReportsConstants.LABEL_FREQUENCY, nonNull(frequency));
        r = writeRow(sheet, r, ReportsConstants.LABEL_REPORT_TYPE, nonNull(reportType));
        r = writeRow(sheet, r, ReportsConstants.LABEL_REPORT_CREATION_DATE, today.format(dmy));

        if (frequency != null) {
            switch (frequency) {
                case DAILY -> r = writeDailyRows(sheet, r, today, dmy);
                case WEEKLY -> r = writeWeeklyRows(sheet, r, today, dmy);
                case MONTHLY -> r = writeMonthlyRows(sheet, r, today, dmy);
            }
        }

        if (ReportTypeEnum.GENERAL.equals(reportType)) {
            if (hasValue(spec.getDateFieldName())) {
                r = writeRow(sheet, r, ReportsConstants.LABEL_TOTAL_COUNT, String.valueOf(totalCount));
            }
            if (hasValue(spec.getAmountFieldName())) {
                String amt = (totalAmount != null ? totalAmount.toPlainString() : ReportsConstants.ZERO_STRING);
                r = writeRow(sheet, r, ReportsConstants.LABEL_TOTAL_AMOUNT, amt);
            }
        }

        return r + ReportsConstants.ONE_INT;
    }

    private static int writeDailyRows(Sheet sheet, int r, LocalDate today, DateTimeFormatter fmt) {
        LocalDate prev = today.minusDays(ReportsConstants.ONE_LONG);
        return writeRow(sheet, r, ReportsConstants.LABEL_REPORT_FOR_DATE, prev.format(fmt));
    }

    private static int writeWeeklyRows(Sheet sheet, int r, LocalDate today, DateTimeFormatter fmt) {
        LocalDate previousWeekDate = today.minusWeeks(ReportsConstants.ONE_LONG);
        LocalDate start = previousWeekDate.with(DayOfWeek.MONDAY);
        LocalDate end = previousWeekDate.with(DayOfWeek.SUNDAY);
        r = writeRow(sheet, r, ReportsConstants.LABEL_REPORT_FOR_WEEK, start.format(fmt) + ReportsConstants.SPACE_DASH_SPACE + end.format(fmt));
        r = writeRow(sheet, r, ReportsConstants.LABEL_FROM_DATE, start.format(fmt));
        return writeRow(sheet, r, ReportsConstants.LABEL_TO_DATE, end.format(fmt));
    }

    private static int writeMonthlyRows(Sheet sheet, int r, LocalDate today, DateTimeFormatter fmt) {
        LocalDate date = today.minusMonths(ReportsConstants.ONE_LONG);
        LocalDateTime start = date.withDayOfMonth(ReportsConstants.ONE_INT).atStartOfDay();
        LocalDateTime end = date.withDayOfMonth(date.lengthOfMonth()).atTime(LocalTime.MAX);
        YearMonth ym = YearMonth.from(date);
        String monthLabel = ym.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ReportsConstants.SPACE + ym.getYear();
        r = writeRow(sheet, r, ReportsConstants.LABEL_REPORT_FOR_MONTH, monthLabel);
        r = writeRow(sheet, r, ReportsConstants.LABEL_FROM_DATE, start.format(fmt));
        return writeRow(sheet, r, ReportsConstants.LABEL_TO_DATE, end.format(fmt));
    }

    private static boolean hasValue(String s) {
        return s != null && !s.isBlank();
    }

    private static int writeRow(Sheet sheet, int r, String key, String value) {
        Row row = sheet.createRow(r);
        row.createCell(ReportsConstants.ZERO_INT).setCellValue(key);
        row.createCell(ReportsConstants.ONE_INT).setCellValue(value);
        return r + ReportsConstants.ONE_INT;
    }

    private static int writeRow(Sheet sheet, int r, String label, String value, XlsxStyleBundle styles) {
        Row row = sheet.createRow(r++);
        Cell k = row.createCell(ReportsConstants.ZERO_INT);
        Cell v = row.createCell(ReportsConstants.ONE_INT);
        k.setCellValue(label);
        k.setCellStyle(styles.header());
        v.setCellValue(value);
        v.setCellStyle(styles.body());
        return r;
    }

    private static BigDecimal toBD(Object o) {
        if (o == null) return BigDecimal.ZERO;
        try {
            return new BigDecimal(o.toString());
        } catch (Exception e) {
            return BigDecimal.ZERO;
        }
    }

    public static int writeTrailerSummary(Sheet sheet, int startRow, XlsxStyleBundle styles, ReportSpec spec, long totalCount, BigDecimal totalAmount) {
        int rowIndex = startRow;
        Row titleRow = sheet.createRow(rowIndex++);
        Cell titleCell = titleRow.createCell(0);
        titleCell.setCellValue("SUMMARY");
        titleCell.setCellStyle(styles.header());
        Row countRow = sheet.createRow(rowIndex++);
        Cell countLabel = countRow.createCell(0);
        countLabel.setCellValue("Total Count");
        countLabel.setCellStyle(styles.header());
        Cell countValue = countRow.createCell(1);
        countValue.setCellValue(totalCount);
        countValue.setCellStyle(styles.body());
        Row amountRow = sheet.createRow(rowIndex++);
        Cell amountLabel = amountRow.createCell(0);
        amountLabel.setCellValue("Total Amount");
        amountLabel.setCellStyle(styles.header());
        Cell amountValue = amountRow.createCell(1);
        amountValue.setCellValue(totalAmount.doubleValue());
        amountValue.setCellStyle(styles.body());
        return rowIndex;
    }

    public static int writeSummaryXlsx(Sheet sheet, int startRow, XlsxStyleBundle styles, ReportSpec spec) {
        int rowIndex = startRow;
        LocalDate today = LocalDate.now();
        DateTimeFormatter df = DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY);
        rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_NAME, spec.getOutputFileName());
        rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FREQUENCY, spec.getReportFrequency() != null ? spec.getReportFrequency().name() : "");
        rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_CREATION_DATE, today.format(df));
        LocalDate filteredDate = resolveFilteredDate(spec);
        if (spec.hasExecutionDateRange()) {
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_FORDATE, spec.getExecutionFromDate().toString());
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_TODATE, spec.getExecutionToDate().toString());
        } else if (EnumHelper.ReportFrequencyEnum.DAILY.equals(spec.getReportFrequency())) {
            LocalDate value = filteredDate != null ? filteredDate : today.minusDays(1);
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_DATE, value.format(df));
        } else if (EnumHelper.ReportFrequencyEnum.WEEKLY.equals(spec.getReportFrequency())) {
            LocalDate prevWeek = today.minusWeeks(1);
            LocalDate from = prevWeek.with(DayOfWeek.MONDAY);
            LocalDate to = prevWeek.with(DayOfWeek.SUNDAY);
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_WEEK, from.format(df) + " - " + to.format(df));
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_FORDATE, from.toString());
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_TODATE, to.toString());
        } else if (EnumHelper.ReportFrequencyEnum.MONTHLY.equals(spec.getReportFrequency())) {
            YearMonth prevMonth = YearMonth.now().minusMonths(1);
            String label = prevMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " " + prevMonth.getYear();
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_MONTH, label);
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_FORDATE, prevMonth.atDay(1).toString());
            rowIndex = writeMetaRow(sheet, rowIndex, styles, ReportsConstants.REPORT_LABEL_FOR_TODATE, prevMonth.atEndOfMonth().toString());
        }
        rowIndex++;
        return rowIndex;
    }

    private static LocalDate resolveFilteredDate(ReportSpec spec) {
        if (!Boolean.TRUE.equals(spec.isFiltersRequired()) || spec.getFilters() == null || spec.getDateFieldName() == null) {
            return null;
        }
        for (SearchFilterRequest filter : spec.getFilters()) {
            String operator = hasValue(filter.getOperator()) ? filter.getOperator() : ReportsConstants.FILTER_OPERATOR_EQ;
            if (filter.isDateGroup()
                    && ReportsConstants.FILTER_OPERATOR_EQ.equals(operator)
                    && spec.getDateFieldName().equals(filter.getFieldName())) {
                return parseFilterDate(filter.getFieldValue());
            }
        }
        return null;
    }

    private static LocalDate parseFilterDate(String value) {
        if (!hasValue(value)) return null;
        try {
            String datePart = value.contains("T") ? value.substring(0, 10) : value;
            return LocalDate.parse(datePart);
        } catch (Exception e) {
            return null;
        }
    }

    private static int writeMetaRow(Sheet sheet, int rowIndex, XlsxStyleBundle styles, String label, String value) {
        Row row = sheet.createRow(rowIndex++);
        Cell keyCell = row.createCell(0);
        keyCell.setCellValue(label);
        keyCell.setCellStyle(styles.header());
        Cell valueCell = row.createCell(1);
        valueCell.setCellValue(value != null ? value : "");
        valueCell.setCellStyle(styles.body());
        return rowIndex;
    }

    private static String nonNull(Object o) {
        return (o == null) ? ReportsConstants.EMPTY_STRING : o.toString();
    }

}
