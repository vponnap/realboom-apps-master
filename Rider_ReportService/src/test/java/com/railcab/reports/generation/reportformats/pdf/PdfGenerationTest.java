package com.railcab.reports.generation.reportformats.pdf;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import java.awt.image.BufferedImage;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import javax.imageio.ImageIO;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.util.ReflectionTestUtils;

import com.itextpdf.text.Font;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfReader;
import com.itextpdf.text.pdf.parser.PdfTextExtractor;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.generation.reportformats.pdf.exception.PdfRenderingException;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;

class PdfGenerationTest {

	private S3Service s3;
	private TemplateConfigRepository templates;
	private PdfGenerator generator;

	@BeforeEach
	void setUp() {
		s3 = mock(S3Service.class);
		templates = mock(TemplateConfigRepository.class);
		generator = new PdfGenerator(s3, templates);
		ReflectionTestUtils.setField(generator, "region", "r");
		ReflectionTestUtils.setField(generator, "bucketName", "b");
		ReflectionTestUtils.setField(generator, "accessKey", "a");
		ReflectionTestUtils.setField(generator, "secretKey", "s");
		ReflectionTestUtils.setField(generator, "bucketPath", "p");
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
		c.setHeaderText("Acme Report");
		c.setFooterText("Confidential");
		c.setWatermarkText("DRAFT");
		c.setShowGeneratedDate(true);
		c.setShowPageNumber(true);
		c.setHeaderBgColor("#CCCCCC");
		c.setBorderColor("#000000");
		c.setRowStripColor("#EEEEEE");
		c.setShowSummary(true);
		return c;
	}

	private static ReportSpec spec(ReportTypeEnum type) {
		ReportSpec s = new ReportSpec();
		s.setReportType(type);
		s.setTemplateCode("T1");
		s.setOutputFileName("Daily");
		s.setHeaderColumns(List.of("id", "amount"));
		s.setAmountFieldName("amount");
		s.setReportFrequency(ReportFrequencyEnum.DAILY);
		return s;
	}

	private static String text(byte[] pdf) throws IOException {
		PdfReader reader = new PdfReader(pdf);
		try {
			StringBuilder sb = new StringBuilder();
			for (int i = 1; i <= reader.getNumberOfPages(); i++) {
				sb.append(PdfTextExtractor.getTextFromPage(reader, i)).append('\n');
			}
			return sb.toString();
		} finally {
			reader.close();
		}
	}

	private static byte[] png() throws IOException {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		ImageIO.write(new BufferedImage(4, 4, BufferedImage.TYPE_INT_RGB), "png", out);
		return out.toByteArray();
	}

	@Test
	void generalReportRendersHeadersRowsSummaryAndFooter() throws Exception {
		List<Map<String, Object>> rows = List.of(row("id", "A1", "amount", "10.50"), row("id", "A2", "amount", 4),
				row("id", "A3", "amount", null));
		byte[] pdf = generator.generatePdfGeneric(cfg(), rows.iterator(), spec(ReportTypeEnum.GENERAL), null);

		String t = text(pdf);
		assertTrue(t.contains("Acme Report"));
		assertTrue(t.contains("Confidential"));
		assertTrue(t.contains("Page 1"));
		assertTrue(t.contains("A1"));
		assertTrue(t.contains("Total Count"));
		assertTrue(t.contains("14.50"), "sum of the amount column");
	}

	@Test
	void customizedHeadersAreUsedAsColumnTitles() throws Exception {
		ReportSpec s = spec(ReportTypeEnum.GENERAL);
		Map<String, String> headers = new LinkedHashMap<>();
		headers.put("merchant.name", "Merchant");
		headers.put("amount", "Value");
		s.setCustomizedHeaderColumns(headers);
		TemplateConfig c = cfg();
		c.setShowSummary(false);
		byte[] pdf = generator.generatePdfGeneric(c, List.of(row("merchant", Map.of("name", "Acme"), "amount", 3)).iterator(), s,
				null);
		String t = text(pdf);
		assertTrue(t.contains("Merchant"));
		assertTrue(t.contains("Value"));
	}

	@Test
	void emptyDataShowsNoDataMessageAndLargeDataSpansBatchesAndPages() throws Exception {
		TemplateConfig c = cfg();
		c.setOrientation("LANDSCAPE");
		c.setPaperSize("A3");
		c.setFontFamily("COURIER");
		c.setMargins(Map.of("left", 10, "right", 10, "top", 50, "bottom", 40));
		byte[] empty = generator.generatePdfGeneric(c, null, spec(ReportTypeEnum.GENERAL), null);
		assertTrue(text(empty).contains("No Data Available"));

		List<Map<String, Object>> many = new ArrayList<>();
		for (int i = 0; i < 400; i++) {
			many.add(row("id", "R" + i, "amount", 1));
		}
		byte[] big = generator.generatePdfGeneric(cfg(), many.iterator(), spec(ReportTypeEnum.GENERAL), null);
		PdfReader reader = new PdfReader(big);
		assertTrue(reader.getNumberOfPages() > 1);
		reader.close();
	}

	@Test
	void otherReportTypesAndMissingTypeRenderThePreviewTable() throws Exception {
		byte[] summary = generator.generatePdfGeneric(cfg(), List.<Map<String, Object>>of().iterator(),
				spec(ReportTypeEnum.SUMMARY), null);
		assertTrue(text(summary).contains("Column A"));
		byte[] preview = generator.generatePdfGeneric(cfg(), null, null, null);
		assertTrue(text(preview).contains("Data 1.1"));

		TemplateConfig striped = cfg();
		striped.setRowStriping(true);
		striped.setBorderStyle("DASHED");
		striped.setFontFamily("TIMES_ROMAN");
		striped.setHeaderFontSize(11);
		striped.setBodyFontSize(8);
		assertTrue(text(generator.generatePdfGeneric(striped, null, null, null)).contains("Column B"));
	}

	@Test
	void templateIsLoadedByCodeAndMissingTemplateFails() throws Exception {
		when(templates.findByTemplateCode("T1")).thenReturn(Optional.of(cfg()));
		byte[] pdf = generator.generatePdfGeneric(null, List.<Map<String, Object>>of().iterator(), spec(ReportTypeEnum.GENERAL), null);
		assertTrue(pdf.length > 0);

		when(templates.findByTemplateCode("T1")).thenReturn(Optional.empty());
		ReportSpec s = spec(ReportTypeEnum.GENERAL);
		assertThrows(IllegalStateException.class, () -> generator.generatePdfGeneric(null, null, s, null));
		assertThrows(IllegalStateException.class, () -> generator.writePdf(null, null, new ByteArrayOutputStream(), s, null));
	}

	@Test
	void renderingFailuresAreWrapped() {
		Iterator<Map<String, Object>> bad = new Iterator<>() {
			@Override
			public boolean hasNext() {
				return true;
			}

			@Override
			public Map<String, Object> next() {
				throw new IllegalStateException("cursor");
			}
		};
		assertThrows(PdfRenderingException.class,
				() -> generator.generatePdfGeneric(cfg(), bad, spec(ReportTypeEnum.GENERAL), null));
		assertThrows(PdfRenderingException.class,
				() -> generator.writePdf(cfg(), bad, new ByteArrayOutputStream(), spec(ReportTypeEnum.GENERAL), null));
	}

	@Test
	void writePdfStreamsToTheSuppliedOutput() throws Exception {
		ByteArrayOutputStream out = new ByteArrayOutputStream();
		TemplateConfig c = cfg();
		c.setOrientation("LANDSCAPE");
		c.setMargins(Map.of("left", 20));
		generator.writePdf(c, List.of(row("id", "Z9", "amount", 2)).iterator(), out, spec(ReportTypeEnum.GENERAL), null);
		assertTrue(text(out.toByteArray()).contains("Z9"));

		ByteArrayOutputStream preview = new ByteArrayOutputStream();
		generator.writePdf(cfg(), null, preview, null, null);
		assertTrue(text(preview.toByteArray()).contains("Column A"));

		ByteArrayOutputStream other = new ByteArrayOutputStream();
		generator.writePdf(cfg(), null, other, spec(ReportTypeEnum.DETAILED_SUMMARY), null);
		assertTrue(other.size() > 0);

		OutputStream failing = new OutputStream() {
			@Override
			public void write(int b) throws IOException {
				throw new IOException("closed");
			}
		};
		// the stream failure surfaces from closing the document (iText wraps the IOException)
		RuntimeException thrown = assertThrows(RuntimeException.class,
				() -> generator.writePdf(cfg(), null, failing, spec(ReportTypeEnum.GENERAL), null));
		Throwable root = thrown;
		while (root.getCause() != null) {
			root = root.getCause();
		}
		assertEquals("closed", root.getMessage());
	}

	@Test
	void logoIsEmbeddedWhenTheStoreReturnsAnImage() throws Exception {
		TemplateConfig c = cfg();
		FileUploadMetadata logo = new FileUploadMetadata();
		logo.setFilePath("s3://bucket/logo.png");
		c.setLogoAsset(logo);
		when(s3.extractObjectKeyFromS3Url(anyString())).thenReturn("logo.png");
		when(s3.loadMultipartFileFromS3(anyString(), anyString(), anyString(), anyString(), anyString()))
				.thenReturn(new MockMultipartFile("f", "logo.png", "image/png", png()));
		byte[] withLogo = generator.generatePdfGeneric(c, null, null, null);
		PdfReader reader = new PdfReader(withLogo);
		assertTrue(reader.getPageResources(1).getAsDict(com.itextpdf.text.pdf.PdfName.XOBJECT) != null);
		reader.close();

		// a failing store must not break the report
		when(s3.loadMultipartFileFromS3(anyString(), anyString(), anyString(), anyString(), anyString()))
				.thenThrow(new IllegalStateException("s3 down"));
		assertTrue(text(generator.generatePdfGeneric(c, null, null, null)).contains("Acme Report"));
		doReturn(new MockMultipartFile("f", new byte[0])).when(s3).loadMultipartFileFromS3(anyString(), anyString(),
				anyString(), anyString(), anyString());
		assertTrue(generator.generatePdfGeneric(c, null, null, null).length > 0);
	}

	@Test
	void summaryHeaderAndFooterCoverEveryFrequency() {
		Font f = new Font();
		for (ReportFrequencyEnum fr : new ReportFrequencyEnum[] { null, ReportFrequencyEnum.DAILY,
				ReportFrequencyEnum.WEEKLY, ReportFrequencyEnum.MONTHLY, ReportFrequencyEnum.CUSTOM }) {
			ReportSpec s = spec(ReportTypeEnum.GENERAL);
			s.setReportFrequency(fr);
			PdfPTable header = PdfGenerator.buildSummaryHeader(s, f, f);
			int expectedRows = switch (fr == null ? ReportFrequencyEnum.CUSTOM : fr) {
			case DAILY -> 4;
			case WEEKLY, MONTHLY -> 6;
			default -> 3;
			};
			assertEquals(expectedRows, header.getRows().size());
		}
		ReportSpec range = spec(ReportTypeEnum.GENERAL);
		range.setCustomFromDate(java.time.LocalDate.of(2024, 1, 1));
		range.setCustomToDate(java.time.LocalDate.of(2024, 1, 2));
		assertEquals(5, PdfGenerator.buildSummaryHeader(range, f, f).getRows().size());

		assertEquals(2, PdfGenerator.buildSummaryFooter(spec(ReportTypeEnum.GENERAL), 3, BigDecimal.TEN, f, f).getRows().size());
		ReportSpec noAmount = spec(ReportTypeEnum.GENERAL);
		noAmount.setAmountFieldName(null);
		assertEquals(1, PdfGenerator.buildSummaryFooter(noAmount, 3, BigDecimal.TEN, f, f).getRows().size());
		assertEquals(0, PdfGenerator.buildSummaryFooter(spec(ReportTypeEnum.SUMMARY), 3, BigDecimal.TEN, f, f).getRows().size());
	}
}
