package com.railcab.reports.generation.reportformats.xlsx;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;

import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.util.file.FileWriterUtilHelper;
import com.railcab.reports.generation.reportformats.xlsx.builder.XlsxGeneralBuilder;
import com.railcab.reports.generation.reportformats.xlsx.builder.XlsxGenericBodyBuilder;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBuilder;
import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFSheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.reportformats.xlsx.exception.XlsxGenerationException;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;

import lombok.extern.slf4j.Slf4j;

/**
 * XLSXGenerator is the central orchestration component responsible for
 * generating Excel workbooks (XLSX files) for all supported report types
 * defined under {@link ReportTypeEnum}. This includes:
 *
 * <ul>
 * <li>{@link ReportTypeEnum#GENERAL} – Flat, tabular reports</li>
 * <li>{@link ReportTypeEnum#SUMMARY} – Summary-only sheets</li>
 * <li>{@link ReportTypeEnum#DETAILED_SUMMARY} – Multi-dimension grouped
 * summaries</li>
 * <li>Default GENERIC BODY export for fallback cases</li>
 * </ul>
 *
 * <p>
 * The generator performs the following operations:
 * <ol>
 * <li>Validates {@link TemplateConfig} and initializes SXSSFWorkbook</li>
 * <li>Consumes the MongoDB iterator and materializes rows as
 * List&lt;Map&lt;String,Object&gt;&gt;</li>
 * <li>Calculates <b>total count</b> and <b>total amount</b></li>
 * <li>Builds Excel style bundles through {@link XlsxStyleBuilder}</li>
 * <li>Selects the appropriate builder based on
 * {@link ReportSpec#getReportType()}</li>
 * <li>Delegates sheet creation to: <br/>
 * <li>Streams workbook output into a byte[] for file download</li>
 * </ol>
 *
 * <p>
 * This generator supports:
 * <ul>
 * <li>Large dataset handling through SXSSFWorkbook row streaming</li>
 * <li>Encrypted PAN handling via AES decryption provided to child builders</li>
 * <li>Automatic memory compression and temp file cleanup</li>
 * </ul>
 *
 * <p>
 * On error, this method logs details and throws a
 * {@link XlsxGenerationException} with root cause attached.
 * </p>
 */
@Component
@Slf4j
public class XLSXGenerator {

	private static TemplateConfigRepository templateConfigRepository;

	public XLSXGenerator(TemplateConfigRepository templateConfigRepository) {
		XLSXGenerator.templateConfigRepository = templateConfigRepository;
	}

	/**
	 * Generates a complete XLSX file (as byte array) for the given template, spec,
	 * and dataset.
	 *
	 * <p>
	 * This method is the unified entry point for all XLSX report generation logic
	 * in the reporting engine. Based on the configured {@link ReportTypeEnum}, it
	 * automatically routes the request to the correct sheet builder.
	 *
	 * <h3>Generation Workflow</h3>
	 * <ol>
	 * <li>Validate {@code TemplateConfig}</li>
	 * <li>Collect documents from iterator (if present)</li>
	 * <li>Count rows and compute total amount using
	 * <li>Initialize a streaming {@link SXSSFWorkbook} with memory window</li>
	 * <li>Create style bundle via {@link XlsxStyleBuilder}</li>
	 * <li>Route generation based on {@code spec.getReportType()}</li>
	 * <li>Write workbook to byte[]</li>
	 * </ol>
	 *
	 * <h3>Supported Report Types</h3>
	 * <ul>
	 * <li>{@code GENERAL} → {@link XlsxGeneralBuilder}</li>
	 * <li>{@code null or unknown} → {@link XlsxGenericBodyBuilder}</li>
	 * </ul>
	 *
	 * @param cfg    Template settings such as paper size, fonts, header visibility,
	 *               summary section toggle, and sheet naming rules
	 * @param spec   Report specification including report type, header mappings,
	 *               sensitive fields, amount field, grouping rules, etc.
	 * @param docs   Iterator of MongoDB documents already transformed into
	 *               Map&lt;String,Object&gt; rows
	 * @param aesKey AES decryption key used for sensitive fields (PAN masking,
	 *               etc.)
	 * @return byte array of the fully constructed XLSX workbook
	 * @throws IOException             This is for Template Preview
	 * @throws XlsxGenerationException if XLSX generation fails for any reason (IO,
	 *                                 template issues, builder errors)
	 */
	public static byte[] generateXlsxGeneric(TemplateConfig cfg, Iterator<Map<String, Object>> docs, ReportSpec spec,
			String aesKey) throws IOException {
		if (docs == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_DOCS_ITERATOR_NULL);
		}
		if (spec == null && cfg == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_OR_SPEC_REQUIRED);
		}
		String templateName = spec != null ? spec.getTemplateCode() : cfg.getTemplateCode();
		log.info(ReportsConstants.LOG_XLSX_GEN_STARTED, templateName);
		// Load template if missing
		if (cfg == null) {
			cfg = templateConfigRepository.findByTemplateCodeNotDeleted(templateName).orElse(null);
			log.info(ReportsConstants.LOG_TEMPLATE_LOADED_FROM_DB, cfg);
		}
		if (cfg == null) {
			throw new XlsxGenerationException(ReportsConstants.ERR_TEMPLATE_NOT_FOUND_PREFIX + templateName, null);
		}
		log.info(ReportsConstants.LOG_XLSX_GEN_STARTING);
		SXSSFWorkbook wb = new SXSSFWorkbook(ReportsConstants.SXSSF_ROW_ACCESS_WINDOW);
		wb.setCompressTempFiles(true);
		try (ByteArrayOutputStream out = new ByteArrayOutputStream(ReportsConstants.XLSX_INITIAL_BUFFER_SIZE)) {
			wb.setCompressTempFiles(true);
			XlsxStyleBundle styles = XlsxStyleBuilder.buildStyles(wb, cfg);
			ReportTypeEnum type = spec != null ? spec.getReportType() : null;
			try {
				if (type == ReportTypeEnum.GENERAL) {
					XlsxGeneralBuilder.buildGeneralSheetStreaming(wb, styles, cfg, spec, docs, aesKey);
				} else {
					XlsxGenericBodyBuilder.buildGenericBodySheet(wb, styles, cfg, docs);
				}
			} catch (Exception e) {
				log.error(ReportsConstants.LOG_XLSX_SHEET_BUILD_FAILED, e);
				throw new XlsxGenerationException(ReportsConstants.ERR_XLSX_SHEET_BUILD_FAILED, e);
			}
			wb.write(out);
			log.info(ReportsConstants.LOG_XLSX_GEN_SUCCESS, out.size() / ReportsConstants.KB_DIVISOR);
			return out.toByteArray();
		} catch (XlsxGenerationException e) {
			throw e;
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_XLSX_GEN_FAILED, e);
			throw new XlsxGenerationException(ReportsConstants.ERR_XLSX_GEN_FAILED, e);
		} finally {
			try {
				wb.close();
			} catch (IOException ioe) {
				log.warn(ReportsConstants.LOG_XLSX_CLOSE_FAILED, ioe);
			}
		}
	}

	public static void writeXlsx(TemplateConfig cfg, Iterator<Map<String, Object>> docs, OutputStream outputStream,
			ReportSpec spec, String aesKey) {
		if (docs == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_DOCS_ITERATOR_NULL);
		}
		if (spec == null && cfg == null) {
			throw new IllegalArgumentException(ReportsConstants.ERR_TEMPLATE_OR_SPEC_REQUIRED);
		}
		String templateName = spec != null ? spec.getTemplateCode() : cfg.getTemplateCode();
		log.info(ReportsConstants.LOG_XLSX_GEN_STARTED, templateName);
		if (cfg == null) {
			cfg = templateConfigRepository.findByTemplateCodeNotDeleted(templateName).orElse(null);
			log.info(ReportsConstants.LOG_TEMPLATE_LOADED_FROM_DB, cfg);
		}
		if (cfg == null) {
			throw new XlsxGenerationException(ReportsConstants.ERR_TEMPLATE_NOT_FOUND_PREFIX + templateName, null);
		}
		SXSSFWorkbook wb = new SXSSFWorkbook(ReportsConstants.SXSSF_ROW_ACCESS_WINDOW);
		wb.setCompressTempFiles(true);
		try {
			XlsxStyleBundle styles = XlsxStyleBuilder.buildStyles(wb, cfg);
			ReportTypeEnum type = spec != null ? spec.getReportType() : null;
			int totalCount = 0;
			BigDecimal totalAmount = BigDecimal.ZERO;
//
			if (type == ReportTypeEnum.GENERAL) {
				XlsxGeneralBuilder.buildGeneralSheetStreaming(wb, styles, cfg, spec, docs, aesKey);
			} else {
				XlsxGenericBodyBuilder.buildGenericBodySheet(wb, styles, cfg, docs);
			}
			// STREAM DIRECTLY TO FILE / NETWORK
			wb.write(outputStream);
			outputStream.flush();
			log.info(ReportsConstants.LOG_XLSX_GEN_SUCCESS);
		} catch (Exception e) {
			log.error(ReportsConstants.LOG_XLSX_GEN_FAILED, e);
			throw new XlsxGenerationException(ReportsConstants.ERR_XLSX_GEN_FAILED, e);
		} finally {
			try {
				wb.dispose(); // mandatory for SXSSF temp files
				wb.close();
			} catch (IOException ioe) {
				log.warn(ReportsConstants.LOG_XLSX_CLOSE_FAILED, ioe);
			}
		}
	}

	public static void buildSummarySheet(SXSSFWorkbook wb, XlsxStyleBundle styles, TemplateConfig cfg, ReportSpec spec,
			int totalCount, BigDecimal totalAmount) {
		Sheet sheet = wb.createSheet(ReportsConstants.SHEET_SUMMARY);
		// streaming sheets refuse autoSizeColumn on columns that were never tracked
		if (sheet instanceof SXSSFSheet streamingSheet) {
			streamingSheet.trackAllColumnsForAutoSizing();
		}
		int r = 0;
		r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_NAME,
				FileWriterUtilHelper.nonNull(spec.getOutputFileName()));
		r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FREQUENCY,
				spec.getReportFrequency() != null ? spec.getReportFrequency().name() : ReportsConstants.EMPTY_STRING);
		LocalDate today = LocalDate.now();
		DateTimeFormatter df = DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY);
		r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_CREATION_DATE, today.format(df));
		// -------- DAILY --------
		if (spec.hasExecutionDateRange()) {
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_FORDATE, spec.getExecutionFromDate().toString());
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_TODATE, spec.getExecutionToDate().toString());
		} else if (EnumHelper.ReportFrequencyEnum.DAILY.equals(spec.getReportFrequency())) {
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_DATE, today.minusDays(1).format(df));
		}
		// -------- WEEKLY --------
		else if (EnumHelper.ReportFrequencyEnum.WEEKLY.equals(spec.getReportFrequency())) {
			LocalDate prevWeek = today.minusWeeks(1);
			LocalDate from = prevWeek.with(DayOfWeek.MONDAY);
			LocalDate to = prevWeek.with(DayOfWeek.SUNDAY);
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_WEEK,
					from.format(df) + " - " + to.format(df));
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_FORDATE, from.toString());
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_TODATE, to.toString());
		}
		// -------- MONTHLY --------
		else if (EnumHelper.ReportFrequencyEnum.MONTHLY.equals(spec.getReportFrequency())) {
			YearMonth prevMonth = YearMonth.now().minusMonths(1);
			String label = prevMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + " "
					+ prevMonth.getYear();
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_MONTH, label);
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_FORDATE, prevMonth.atDay(1).toString());
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_FOR_TODATE, prevMonth.atEndOfMonth().toString());
		}
		// -------- TOTALS (GENERAL only, same as PDF) --------
		if (spec.getReportType() == ReportTypeEnum.GENERAL) {
			r = addRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_TOTAL_COUNT, String.valueOf(totalCount));

			if (spec.getAmountFieldName() != null) {
				r = addAmountRow(sheet, r, styles, ReportsConstants.REPORT_LABEL_TOTAL_AMOUNT, totalAmount);
			}
		}
		sheet.autoSizeColumn(0);
		sheet.autoSizeColumn(1);
	}

	private static int addRow(Sheet sheet, int rowNum, XlsxStyleBundle styles, String label, String value) {
		Row row = sheet.createRow(rowNum);
		Cell labelCell = row.createCell(0);
		labelCell.setCellValue(label);
		labelCell.setCellStyle(styles.header());
		Cell valueCell = row.createCell(1);
		valueCell.setCellValue(value);
		valueCell.setCellStyle(styles.body());
		return rowNum + 1;
	}

	private static int addAmountRow(Sheet sheet, int rowNum, XlsxStyleBundle styles, String label, BigDecimal amount) {
		Row row = sheet.createRow(rowNum);
		Cell labelCell = row.createCell(0);
		labelCell.setCellValue(label);
		labelCell.setCellStyle(styles.header());
		Cell amtCell = row.createCell(1);
		amtCell.setCellValue(amount.doubleValue());
		amtCell.setCellStyle(styles.money());
		return rowNum + 1;
	}
}
