package com.railcab.reports.generation.reportformats.xlsx.builder;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Iterator;
import java.util.List;
import java.util.Map;

import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

/**
 * XlsxGenericBodyBuilder is the fallback Excel sheet generator used when no
 * {@link ReportSpec} or {@link ReportTypeEnum} is provided.
 */
@Component
public class XlsxGenericBodyBuilder {

	public static void buildGenericBodySheet(SXSSFWorkbook wb, XlsxStyleBundle styles, TemplateConfig cfg,
			Iterator<Map<String, Object>> rows) {

		String sheetName = (cfg.getSheetName() != null ? cfg.getSheetName() : ReportsConstants.SHEET_GENERIC_DATA);
		Sheet sheet = wb.createSheet(sheetName);
		int rowIndex = ReportsConstants.ZERO_INT;

		if (cfg.isShowSummary()) {
			ReportSpec spec = new ReportSpec();
			spec.setOutputFileName(ReportsConstants.SUMMARY_SHEET_NAME);
			spec.setReportType(ReportTypeEnum.GENERAL);
			spec.setReportFrequency(ReportFrequencyEnum.DAILY);

			int nextRow = ReportsConstants.ZERO_INT;
			long totalCount = ReportsConstants.ZERO_LONG;
			BigDecimal totalAmount = ReportsConstants.BIGDECIMAL_ZERO;

			rowIndex = XlsxSummaryMetaWriter.writeSummaryMeta(sheet, nextRow, spec, totalCount, totalAmount);
		}

		if (Boolean.TRUE.equals(cfg.isFreezeHeaderRow())) {
			sheet.createFreezePane(ReportsConstants.ZERO_INT, ReportsConstants.FREEZE_HEADER_ROW_INDEX);
		}

		List<String> headers = extractHeaders(rows);

		if (headers.isEmpty()) {
			String[] studentHeaders = ReportsConstants.STUDENT_HEADERS;
			Row headerRow = sheet.createRow(rowIndex++);
			for (int c = 0; c < studentHeaders.length; c++) {
				Cell cell = headerRow.createCell(c);
				cell.setCellValue(studentHeaders[c]);
				cell.setCellStyle(styles.header());
			}

			for (int r = ReportsConstants.ZERO_INT; r < ReportsConstants.STUDENT_SAMPLE_ROW_COUNT; r++) {
				Row dataRow = sheet.createRow(rowIndex++);

				Cell nameCell = dataRow.createCell(ReportsConstants.STUDENT_COL_NAME);
				nameCell.setCellValue(ReportsConstants.STUDENT_NAME_PREFIX + (r + ReportsConstants.SERIAL_START));
				nameCell.setCellStyle(styles.body());

				String[] classes = ReportsConstants.STUDENT_CLASSES;
				Cell classCell = dataRow.createCell(ReportsConstants.STUDENT_COL_CLASS);
				classCell.setCellValue(classes[(int) (Math.random() * classes.length)]);
				classCell.setCellStyle(styles.body());

				int age = ReportsConstants.STUDENT_MIN_AGE + (int) (Math.random() * ReportsConstants.STUDENT_AGE_RANGE);
				Cell ageCell = dataRow.createCell(ReportsConstants.STUDENT_COL_AGE);
				ageCell.setCellValue(age);
				ageCell.setCellStyle(styles.body());

				String[] grades = ReportsConstants.STUDENT_GRADES;
				Cell gradeCell = dataRow.createCell(ReportsConstants.STUDENT_COL_GRADE);
				gradeCell.setCellValue(grades[(int) (Math.random() * grades.length)]);
				gradeCell.setCellStyle(styles.body());

				LocalDate randomDate = LocalDate.now()
						.minusDays((long) (Math.random() * ReportsConstants.STUDENT_JOIN_DAYS_RANGE));
				Cell dateCell = dataRow.createCell(ReportsConstants.STUDENT_COL_JOIN_DATE);
				dateCell.setCellValue(randomDate.toString());
				dateCell.setCellStyle(styles.body());
			}

			return;
		}

		Row headerRow = sheet.createRow(rowIndex++);
		for (int i = ReportsConstants.ZERO_INT; i < headers.size(); i++) {
			Cell cell = headerRow.createCell(i);
			cell.setCellValue(headers.get(i));
			cell.setCellStyle(styles.header());
		}

		if (Boolean.TRUE.equals(cfg.isAutoFitColumns())) {
			for (int i = ReportsConstants.ZERO_INT; i < headers.size(); i++) {
				try {
					sheet.autoSizeColumn(i);
				} catch (Exception ignored) {
				}
			}
		}
	}

	private static List<String> extractHeaders(Iterator<Map<String, Object>> rows) {
		if (rows == null || !rows.hasNext()) {
			return Collections.emptyList();
		}
		Map<String, Object> firstRow = rows.next();
		List<String> headers = new ArrayList<>(firstRow.keySet());
		List<Map<String, Object>> buffer = new ArrayList<>();
		buffer.add(firstRow);
		return headers;
	}

}
