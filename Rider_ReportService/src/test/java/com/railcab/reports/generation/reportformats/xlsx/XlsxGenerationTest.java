package com.railcab.reports.generation.reportformats.xlsx;

import static org.junit.jupiter.api.Assertions.*;

import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.railcab.reports.constants.ReportsConstants;
import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import org.apache.poi.ss.usermodel.Cell;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.generation.reportformats.xlsx.builder.XlsxSummaryMetaWriter;
import com.railcab.reports.generation.reportformats.xlsx.exception.XlsxGenerationException;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBuilder;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

class XlsxGenerationTest {

	private TemplateConfigRepository templates;

	@BeforeAll
	static void headless() {
		System.setProperty("java.awt.headless", "true");
	}

	@BeforeEach
	void setUp() {
		templates = mock(TemplateConfigRepository.class);
		new XLSXGenerator(templates);
	}

	private static Map<String, Object> row(Object... kv) {
		Map<String, Object> m = new LinkedHashMap<>();
		for (int i = 0; i < kv.length; i += 2) {
			m.put((String) kv[i], kv[i + 1]);
		}
		return m;
	}

	private static TemplateConfig cfg() {
		TemplateConfig c = new TemplateConfig();
		c.setTemplateCode("T1");
		c.setSheetName("Data");
		c.setHeaderBold(true);
		c.setCellBorder(true);
		c.setWrapText(true);
		c.setXlsheaderBgColor("#336699");
		c.setXlsHeaderFontSize(12);
		c.setXlsBodyFontSize(10);
		c.setXlsHeaderFontFamily("Arial");
		c.setXlsBodyFontFamily("Arial");
		return c;
	}

	private static ReportSpec generalSpec() {
		ReportSpec s = new ReportSpec();
		s.setReportType(ReportTypeEnum.GENERAL);
		s.setOutputFileName("Daily");
		s.setTemplateCode("T1");
		s.setHeaderColumns(List.of("id", "amount", "when"));
		s.setAmountFieldName("amount");
		return s;
	}

	private static XSSFWorkbook read(byte[] bytes) throws IOException {
		return new XSSFWorkbook(new ByteArrayInputStream(bytes));
	}

	@Test
	void generalReportContainsHeadersRowsAndTrailer() throws Exception {
		List<Map<String, Object>> rows = List.of(
				row("id", "A1", "amount", 10.5, "when", LocalDate.of(2024, 1, 2)),
				row("id", "A2", "amount", "1,234.50", "when", LocalDateTime.of(2024, 1, 2, 3, 4, 5)),
				row("id", "A3", "amount", "n/a", "when", new Date(0L)),
				row("id", "A4", "amount", null, "when", LocalDateTime.of(2024, 1, 2, 0, 0)));

		byte[] bytes = XLSXGenerator.generateXlsxGeneric(cfg(), rows.iterator(), generalSpec(), null);

		try (XSSFWorkbook wb = read(bytes)) {
			assertEquals(1, wb.getNumberOfSheets());
			Sheet sheet = wb.getSheetAt(0);
			assertTrue(sheet.getSheetName().startsWith("Daily_"));
			boolean sawHeader = false;
			boolean sawA1 = false;
			double total = -1;
			for (Row r : sheet) {
				Cell c0 = r.getCell(0);
				if (c0 == null) {
					continue;
				}
				String v = c0.getCellType() == org.apache.poi.ss.usermodel.CellType.STRING ? c0.getStringCellValue() : "";
				if (v.equals("id")) {
					sawHeader = true;
					assertEquals("amount", r.getCell(1).getStringCellValue());
				}
				if (v.equals("A1")) {
					sawA1 = true;
					assertEquals(10.5, r.getCell(1).getNumericCellValue());
				}
				if (v.equals("Total Amount")) {
					total = r.getCell(1).getNumericCellValue();
				}
			}
			assertTrue(sawHeader && sawA1);
			assertEquals(1245.0, total, 0.0001);
		}
	}

	@Test
	void rowsOverTheConfiguredLimitSpillToANewSheetWithRepeatedHeader() throws Exception {
		ReportSpec spec = generalSpec();
		spec.setXlsxRowsPerSheetLimit(10L);
		List<Map<String, Object>> rows = new ArrayList<>();
		for (int i = 0; i < 25; i++) {
			rows.add(row("id", "R" + i, "amount", i, "when", "x"));
		}
		byte[] bytes = XLSXGenerator.generateXlsxGeneric(cfg(), rows.iterator(), spec, null);
		try (XSSFWorkbook wb = read(bytes)) {
			assertTrue(wb.getNumberOfSheets() > 1);
			assertTrue(wb.getSheetName(1).endsWith("_2"));
			assertEquals("id", wb.getSheetAt(1).getRow(0).getCell(0).getStringCellValue());
		}
	}

	@Test
	void largeBatchesAreFlushedInChunks() throws Exception {
		ReportSpec spec = generalSpec();
		List<Map<String, Object>> rows = new ArrayList<>();
		for (int i = 0; i < 900; i++) {
			rows.add(row("id", "R" + i, "amount", 1, "when", "x"));
		}
		byte[] bytes = XLSXGenerator.generateXlsxGeneric(cfg(), rows.iterator(), spec, null);
		try (XSSFWorkbook wb = read(bytes)) {
			assertTrue(wb.getSheetAt(0).getLastRowNum() > 900);
		}
	}

	@Test
	void aBrokenCursorEndsTheDataSectionInsteadOfFailing() throws Exception {
		Iterator<Map<String, Object>> broken = new Iterator<>() {
			private int n;

			@Override
			public boolean hasNext() {
				if (n >= 1) {
					throw new IllegalStateException("cursor closed");
				}
				return true;
			}

			@Override
			public Map<String, Object> next() {
				n++;
				return row("id", "only", "amount", 1, "when", "x");
			}
		};
		byte[] bytes = XLSXGenerator.generateXlsxGeneric(cfg(), broken, generalSpec(), null);
		try (XSSFWorkbook wb = read(bytes)) {
			boolean found = false;
			for (Row r : wb.getSheetAt(0)) {
				if (r.getCell(0) != null && "only".equals(r.getCell(0).toString())) {
					found = true;
				}
			}
			assertTrue(found);
		}
	}

	@Test
	void nonGeneralTypeUsesTheGenericBody() throws Exception {
		TemplateConfig c = cfg();
		c.setShowSummary(true);
		c.setFreezeHeaderRow(true);
		c.setAutoFitColumns(true);
		ReportSpec spec = new ReportSpec();
		spec.setReportType(ReportTypeEnum.SUMMARY);
		spec.setTemplateCode("T1");
		byte[] bytes = XLSXGenerator.generateXlsxGeneric(c, List.of(row("col1", 1, "col2", 2)).iterator(), spec, null);
		try (XSSFWorkbook wb = read(bytes)) {
			assertEquals("Data", wb.getSheetAt(0).getSheetName());
			boolean header = false;
			for (Row r : wb.getSheetAt(0)) {
				if (r.getCell(0) != null && "col1".equals(r.getCell(0).toString())) {
					header = true;
				}
			}
			assertTrue(header);
		}
	}

	@Test
	void genericBodyWithoutRowsWritesSampleData() throws Exception {
		TemplateConfig c = cfg();
		c.setSheetName(null);
		byte[] bytes = XLSXGenerator.generateXlsxGeneric(c, new ArrayList<Map<String, Object>>().iterator(), null, null);
		try (XSSFWorkbook wb = read(bytes)) {
			assertTrue(wb.getSheetAt(0).getLastRowNum() > 0);
		}
	}

	@Test
	void templateIsLoadedByCodeWhenNotSupplied() throws Exception {
		when(templates.findByTemplateCodeNotDeleted("T1")).thenReturn(Optional.of(cfg()));
		byte[] bytes = XLSXGenerator.generateXlsxGeneric(null, List.of(row("id", "A", "amount", 1, "when", "x")).iterator(),
				generalSpec(), null);
		assertTrue(bytes.length > 0);
	}

	@Test
	void missingTemplateOrInputsAreRejected() {
		Iterator<Map<String, Object>> empty = new ArrayList<Map<String, Object>>().iterator();
		when(templates.findByTemplateCodeNotDeleted("T1")).thenReturn(Optional.empty());
		assertThrows(IllegalArgumentException.class, () -> XLSXGenerator.generateXlsxGeneric(cfg(), null, generalSpec(), null));
		assertThrows(IllegalArgumentException.class, () -> XLSXGenerator.generateXlsxGeneric(null, empty, null, null));
		XlsxGenerationException ex = assertThrows(XlsxGenerationException.class,
				() -> XLSXGenerator.generateXlsxGeneric(null, empty, generalSpec(), null));
		assertTrue(ex.getMessage().contains("T1"));
		assertThrows(IllegalArgumentException.class,
				() -> XLSXGenerator.writeXlsx(cfg(), null, new ByteArrayOutputStream(), generalSpec(), null));
		assertThrows(IllegalArgumentException.class,
				() -> XLSXGenerator.writeXlsx(null, empty, new ByteArrayOutputStream(), null, null));
		assertThrows(XlsxGenerationException.class,
				() -> XLSXGenerator.writeXlsx(null, empty, new ByteArrayOutputStream(), generalSpec(), null));
	}

	@Test
	void sheetBuildFailureIsWrapped() {
		ReportSpec spec = generalSpec();
		spec.setHeaderColumns(null);
		Iterator<Map<String, Object>> bad = new Iterator<>() {
			@Override
			public boolean hasNext() {
				return true;
			}

			@Override
			public Map<String, Object> next() {
				throw new IllegalStateException("boom");
			}
		};
		XlsxGenerationException ex = assertThrows(XlsxGenerationException.class,
				() -> XLSXGenerator.generateXlsxGeneric(cfg(), bad, spec, null));
		assertNotNull(ex.getCause());
	}

	@Test
	void writeXlsxStreamsToTheOutputAndWrapsFailures() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		XLSXGenerator.writeXlsx(cfg(), List.of(row("id", "A", "amount", 2, "when", "x")).iterator(), out, generalSpec(), null);
		try (XSSFWorkbook wb = read(out.toByteArray())) {
			assertEquals(1, wb.getNumberOfSheets());
		}

		ByteArrayOutputStream generic = new ByteArrayOutputStream();
		XLSXGenerator.writeXlsx(cfg(), List.of(row("a", 1)).iterator(), generic, null, null);
		assertTrue(generic.size() > 0);

		OutputStream failing = new OutputStream() {
			@Override
			public void write(int b) throws IOException {
				throw new IOException("closed");
			}
		};
		assertThrows(XlsxGenerationException.class,
				() -> XLSXGenerator.writeXlsx(cfg(), List.of(row("id", "A", "amount", 2, "when", "x")).iterator(), failing,
						generalSpec(), null));
	}

	/** Builds the summary sheet in a fresh workbook (the sheet name is fixed) and returns label to value. */
	private static java.util.Map<String, String> summaryRows(ReportSpec spec, int count, BigDecimal amount)
			throws Exception {
		try (SXSSFWorkbook wb = new SXSSFWorkbook()) {
			XlsxStyleBundle styles = XlsxStyleBuilder.buildStyles(wb, cfg());
			XLSXGenerator.buildSummarySheet(wb, styles, cfg(), spec, count, amount);
			assertEquals(1, wb.getNumberOfSheets());
			java.util.Map<String, String> rows = new java.util.LinkedHashMap<>();
			for (Row r : wb.getSheetAt(0)) {
				rows.put(r.getCell(0).getStringCellValue(), new org.apache.poi.ss.usermodel.DataFormatter().formatCellValue(r.getCell(1)));
			}
			return rows;
		}
	}

	@Test
	void summarySheetListsFrequencyDependentRows() throws Exception {
		ReportSpec none = generalSpec();
		none.setReportFrequency(null);
		java.util.Map<String, String> plain = summaryRows(none, 3, new BigDecimal("12.5"));
		assertEquals("", plain.get(ReportsConstants.REPORT_LABEL_FREQUENCY));
		assertEquals("3", plain.get(ReportsConstants.REPORT_LABEL_TOTAL_COUNT));

		ReportSpec daily = generalSpec();
		daily.setReportFrequency(ReportFrequencyEnum.DAILY);
		assertTrue(summaryRows(daily, 3, BigDecimal.ONE).containsKey(ReportsConstants.REPORT_LABEL_FOR_DATE));

		ReportSpec weekly = generalSpec();
		weekly.setReportFrequency(ReportFrequencyEnum.WEEKLY);
		java.util.Map<String, String> week = summaryRows(weekly, 3, BigDecimal.ONE);
		assertTrue(week.containsKey(ReportsConstants.REPORT_LABEL_FOR_WEEK));
		assertTrue(week.containsKey(ReportsConstants.REPORT_LABEL_FOR_FORDATE));
		assertTrue(week.containsKey(ReportsConstants.REPORT_LABEL_FOR_TODATE));

		ReportSpec monthly = generalSpec();
		monthly.setReportFrequency(ReportFrequencyEnum.MONTHLY);
		assertTrue(summaryRows(monthly, 3, BigDecimal.ONE).containsKey(ReportsConstants.REPORT_LABEL_FOR_MONTH));

		ReportSpec noAmount = generalSpec();
		noAmount.setAmountFieldName(null);
		noAmount.setReportType(ReportTypeEnum.SUMMARY);
		java.util.Map<String, String> summaryOnly = summaryRows(noAmount, 0, BigDecimal.ZERO);
		assertFalse(summaryOnly.containsKey(ReportsConstants.REPORT_LABEL_TOTAL_COUNT));
		assertFalse(summaryOnly.containsKey(ReportsConstants.REPORT_LABEL_TOTAL_AMOUNT));
	}

	@Test
	void styleBuilderToleratesBadColorsAndDefaults() throws Exception {
		try (SXSSFWorkbook wb = new SXSSFWorkbook()) {
			TemplateConfig bad = new TemplateConfig();
			bad.setXlsheaderBgColor("not-a-color");
			XlsxStyleBundle styles = XlsxStyleBuilder.buildStyles(wb, bad);
			assertNotNull(styles.header());
			TemplateConfig blank = new TemplateConfig();
			blank.setXlsheaderBgColor("  ");
			assertNotNull(XlsxStyleBuilder.buildStyles(wb, blank).amountHeader());
		}
	}

	@Test
	void summaryMetaWriterWritesTheMetadataBlock() throws Exception {
		try (XSSFWorkbook wb = new XSSFWorkbook()) {
			Sheet sheet = wb.createSheet("s");
			assertEquals(5, XlsxSummaryMetaWriter.writeSummaryMeta(sheet, 5, null, 0, null));

			ReportSpec daily = generalSpec();
			daily.setReportFrequency(ReportFrequencyEnum.DAILY);
			daily.setDateFieldName("when");
			int next = XlsxSummaryMetaWriter.writeSummaryMeta(sheet, 0, daily, 4, new BigDecimal("9.0"));
			assertTrue(next > 6);
			boolean count = false;
			for (Row r : sheet) {
				if (r.getCell(0) != null && r.getCell(0).toString().toLowerCase().contains("count")) {
					assertEquals("4", r.getCell(1).getStringCellValue());
					count = true;
				}
			}
			assertTrue(count);

			ReportSpec weekly = generalSpec();
			weekly.setReportFrequency(ReportFrequencyEnum.WEEKLY);
			weekly.setOutputFileName(null);
			assertTrue(XlsxSummaryMetaWriter.writeSummaryMeta(wb.createSheet("w"), 0, weekly, 1, null) > 0);
			ReportSpec monthly = generalSpec();
			monthly.setReportFrequency(ReportFrequencyEnum.MONTHLY);
			assertTrue(XlsxSummaryMetaWriter.writeSummaryMeta(wb.createSheet("m"), 0, monthly, 1, BigDecimal.ONE) > 0);
			ReportSpec custom = generalSpec();
			custom.setReportFrequency(ReportFrequencyEnum.CUSTOM);
			custom.setReportType(ReportTypeEnum.SUMMARY);
			assertTrue(XlsxSummaryMetaWriter.writeSummaryMeta(wb.createSheet("c"), 0, custom, 1, BigDecimal.ONE) > 0);
		}
	}

	@Test
	void summaryXlsxUsesTheFilteredDateForDailyReports() throws Exception {
		try (SXSSFWorkbook wb = new SXSSFWorkbook()) {
			XlsxStyleBundle styles = XlsxStyleBuilder.buildStyles(wb, cfg());
			ReportSpec spec = generalSpec();
			spec.setReportFrequency(ReportFrequencyEnum.DAILY);
			spec.setDateFieldName("when");
			spec.setFiltersRequired(true);
			SearchFilterRequest f = new SearchFilterRequest();
			f.setFieldName("when");
			f.setFieldValue("2024-03-04T10:00:00Z");
			f.setDateGroup(true);
			SearchFilterRequest bad = new SearchFilterRequest();
			bad.setFieldName("when");
			bad.setFieldValue("garbage");
			bad.setDateGroup(true);
			spec.setFilters(List.of(bad));
			int unparsable = XlsxSummaryMetaWriter.writeSummaryXlsx(wb.createSheet("bad"), 0, styles, spec);
			assertTrue(unparsable >= 5);
			spec.setFilters(List.of(f));
			Sheet sheet = wb.createSheet("x");
			int next = XlsxSummaryMetaWriter.writeSummaryXlsx(sheet, 0, styles, spec);
			assertTrue(next >= 5);
			boolean sawFilteredDate = false;
			for (Row r : sheet) {
				if (r.getCell(1) != null && r.getCell(1).getStringCellValue().contains("04/03/2024")) {
					sawFilteredDate = true;
				}
			}
			assertTrue(sawFilteredDate);

			for (ReportFrequencyEnum fr : new ReportFrequencyEnum[] { ReportFrequencyEnum.WEEKLY,
					ReportFrequencyEnum.MONTHLY, null }) {
				ReportSpec s = generalSpec();
				s.setReportFrequency(fr);
				assertTrue(XlsxSummaryMetaWriter.writeSummaryXlsx(wb.createSheet("y" + fr), 0, styles, s) > 0);
			}
			ReportSpec range = generalSpec();
			range.setCustomFromDate(LocalDate.of(2024, 1, 1));
			range.setCustomToDate(LocalDate.of(2024, 1, 2));
			assertTrue(XlsxSummaryMetaWriter.writeSummaryXlsx(wb.createSheet("r"), 0, styles, range) > 0);
			assertEquals(3, XlsxSummaryMetaWriter.writeTrailerSummary(wb.createSheet("t"), 0, styles, range, 2, BigDecimal.ONE));
		}
	}
}
