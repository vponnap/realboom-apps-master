package com.railcab.reports.util.report;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Date;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.ss.usermodel.Sheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.bson.Document;
import org.bson.types.ObjectId;
import org.junit.jupiter.api.Test;

import com.railcab.reports.constants.EnumHelper.NetworkType;
import com.railcab.reports.constants.EnumHelper.ReportFormatEnum;
import com.railcab.reports.constants.EnumHelper.SummaryTxnType;
import com.railcab.reports.constants.EnumHelper.XlsxOverflowMode;
import com.railcab.reports.generation.reportformats.csv.CsvDataParserUtil;
import com.railcab.reports.generation.reportformats.xlsx.SummaryAggregator;
import com.railcab.reports.generation.reportformats.xlsx.SummaryAggregator.SummaryMatrix;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.systemconfig.model.SystemConfiguration;
import com.railcab.reports.util.EnvironmentResolver;

class ReportUtilsBehaviourTest {

    private static Map<String, Object> txn(String network, String type, String status, Object amount) {
        Map<String, Object> m = new LinkedHashMap<>();
        m.put("d0139", network);
        m.put("d0136", type);
        m.put("d0134", status);
        m.put("d004", amount);
        return m;
    }

    @Test
    void summaryAggregationCountsAndSumsPerNetworkAndType() throws Exception {
        ReportSpec spec = new ReportSpec();
        spec.setPaymentNetworks(List.of(NetworkType.VISA, NetworkType.MC));
        spec.setSummaryTransactionTypes(List.of(SummaryTxnType.PURCHASE, SummaryTxnType.REFUND));
        List<Map<String, Object>> rows = new ArrayList<>(List.of(txn("VISA", "AUTH", "APPROVED", "10.50"),
                txn("VISA", "AUTH", "APPROVED", "4.50"), txn("MC", "REFUND", "REFUNDED", "3"),
                txn("RUPAY", "AUTH", "APPROVED", "9"), txn("VISA", "VOID", "VOIDED", "9"),
                txn("VISA", "bogus", "APPROVED", "9"), txn("OTHER", "AUTH", "APPROVED", "9"),
                txn("VISA", "AUTH", "UNKNOWN", "9"), txn("VISA", "AUTH", "COMPLETED", "9")));

        SummaryMatrix matrix = SummaryAggregator.aggregateSummaryMatrix(rows.iterator(), spec);

        assertThat(matrix.networkCount()).isEqualTo(2);
        assertThat(matrix.typeCount()).isEqualTo(2);
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XlsxStyleBundle styles = new XlsxStyleBundle(wb.createCellStyle(), wb.createCellStyle(),
                    wb.createCellStyle(), wb.createCellStyle(), wb.createCellStyle(), wb.createCellStyle());
            Sheet sheet = wb.createSheet("s");
            int next = SummaryAggregator.writeSummaryMatrixRows(sheet, 0, spec, matrix, styles);
            int total = SummaryAggregator.writeSummaryTotalRow(sheet, next, matrix, styles);

            assertThat(next).isEqualTo(2);
            assertThat(total).isEqualTo(2);
            Row visa = sheet.getRow(0);
            assertThat(visa.getCell(1).getStringCellValue()).isEqualTo("VISA");
            assertThat(visa.getCell(2).getNumericCellValue()).isEqualTo(2);
            assertThat(visa.getCell(3).getNumericCellValue()).isEqualTo(15.0);
            Row totals = sheet.getRow(2);
            assertThat(totals.getCell(2).getNumericCellValue()).isEqualTo(2);
            assertThat(totals.getCell(4).getNumericCellValue()).isEqualTo(1);
            assertThat(totals.getCell(5).getNumericCellValue()).isEqualTo(3.0);
        }
    }

    @Test
    void summaryDefaultsToTheStandardTransactionTypes() {
        ReportSpec spec = new ReportSpec();
        spec.setPaymentNetworks(List.of(NetworkType.VISA));

        SummaryMatrix matrix = SummaryAggregator.aggregateSummaryMatrix(List.<Map<String, Object>>of().iterator(), spec);

        assertThat(matrix.typeCount()).isEqualTo(6);
        assertThat(SummaryAggregator.buildSummaryHeader(spec)).hasSize(2 + 6 * 2).doesNotContainNull();
        spec.setSummaryTransactionTypes(List.of(SummaryTxnType.VOID));
        assertThat(SummaryAggregator.buildSummaryHeader(spec)).hasSize(4);
        spec.setSummaryTransactionTypes(List.of());
        assertThat(SummaryAggregator.buildSummaryHeader(spec)).hasSize(14);
    }

    @Test
    void rowLimitsPreferTheReportOverrideThenTheSystemDefault() {
        ReportSpec spec = new ReportSpec();
        SystemConfiguration system = new SystemConfiguration();

        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(null, system)).isNull();
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, system)).isNull();
        spec.setReportFormat(ReportFormatEnum.PDF);
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, null)).isNull();
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, system)).isNull();
        system.setMaxAllowedRowCountForPdf(500L);
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, system)).isEqualTo(500L);
        spec.setMaxAllowedRowCountForPdf(100L);
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, system)).isEqualTo(100L);
        spec.setMaxAllowedRowCountForPdf(0L);
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, system)).isEqualTo(500L);
        spec.setReportFormat(ReportFormatEnum.XLSX);
        spec.setMaxAllowedRowCountForXLSX(70L);
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, system)).isEqualTo(70L);
        spec.setReportFormat(ReportFormatEnum.CSV);
        assertThat(ReportRowLimitResolver.resolveMaxAllowedRows(spec, system)).isNull();
    }

    @Test
    void xlsxFileSheetAndOverflowLimitsFallBackThroughTheirSources() {
        SystemConfiguration system = new SystemConfiguration();
        ReportSpec spec = new ReportSpec();

        assertThat(ReportRowLimitResolver.resolveXlsxFileRowLimit(null, null)).isEqualTo(1_000_000L);
        assertThat(ReportRowLimitResolver.resolveXlsxChunkRowLimit(spec, system)).isEqualTo(1_000_000L);
        system.setMaxAllowedRowCountForXLSX(900L);
        assertThat(ReportRowLimitResolver.resolveXlsxFileRowLimit(spec, system)).isEqualTo(900L);
        spec.setMaxAllowedRowCountForXLSX(800L);
        assertThat(ReportRowLimitResolver.resolveXlsxFileRowLimit(spec, system)).isEqualTo(800L);
        system.setXlsxRowsPerFileLimit(700L);
        assertThat(ReportRowLimitResolver.resolveXlsxFileRowLimit(spec, system)).isEqualTo(700L);
        spec.setXlsxRowsPerFileLimit(600L);
        assertThat(ReportRowLimitResolver.resolveXlsxFileRowLimit(spec, system)).isEqualTo(600L);

        long excelMax = ReportRowLimitResolver.resolveXlsxSheetRowLimit(null, null);
        assertThat(excelMax).isGreaterThan(1_000_000L);
        system.setXlsxRowsPerSheetLimit(5000L);
        assertThat(ReportRowLimitResolver.resolveXlsxSheetRowLimit(spec, system)).isEqualTo(5000L);
        spec.setXlsxRowsPerSheetLimit(1L);
        assertThat(ReportRowLimitResolver.resolveXlsxSheetRowLimit(spec, system)).isEqualTo(2L);
        spec.setXlsxRowsPerSheetLimit(Long.MAX_VALUE);
        assertThat(ReportRowLimitResolver.resolveXlsxSheetRowLimit(spec, system)).isEqualTo(excelMax);
        ReportRowLimitResolver.applyResolvedXlsxSheetRowLimit(spec, system);
        assertThat(spec.getXlsxRowsPerSheetLimit()).isEqualTo(excelMax);
        ReportRowLimitResolver.applyResolvedXlsxSheetRowLimit(null, system);

        ReportSpec plain = new ReportSpec();
        SystemConfiguration modes = new SystemConfiguration();
        assertThat(ReportRowLimitResolver.resolveXlsxOverflowMode(null, null)).isEqualTo(XlsxOverflowMode.MULTIPLE_FILES);
        assertThat(ReportRowLimitResolver.resolveXlsxOverflowMode(plain, modes)).isEqualTo(XlsxOverflowMode.MULTIPLE_FILES);
        modes.setXlsxOverflowMode(List.of());
        assertThat(ReportRowLimitResolver.resolveXlsxOverflowMode(plain, modes)).isEqualTo(XlsxOverflowMode.MULTIPLE_FILES);
        modes.setXlsxOverflowMode(List.of(XlsxOverflowMode.CSV_FALLBACK, XlsxOverflowMode.MULTIPLE_SHEETS));
        assertThat(ReportRowLimitResolver.resolveXlsxOverflowMode(plain, modes)).isEqualTo(XlsxOverflowMode.CSV_FALLBACK);
        modes.setXlsxOverflowMode(List.of(XlsxOverflowMode.CSV_FALLBACK, XlsxOverflowMode.MULTIPLE_FILES));
        assertThat(ReportRowLimitResolver.resolveXlsxOverflowMode(plain, modes)).isEqualTo(XlsxOverflowMode.MULTIPLE_FILES);
        plain.setXlsxOverflowMode(XlsxOverflowMode.MULTIPLE_SHEETS);
        assertThat(ReportRowLimitResolver.resolveXlsxOverflowMode(plain, modes)).isEqualTo(XlsxOverflowMode.MULTIPLE_SHEETS);
    }

    @Test
    void overridesMayNotExceedSystemLimitsOrBeNonPositive() {
        ReportSpec spec = new ReportSpec();
        SystemConfiguration system = new SystemConfiguration();
        ReportRowLimitResolver.validateOverrides(null, system);
        ReportRowLimitResolver.validateOverrides(spec, null);
        ReportRowLimitResolver.validateOverrides(spec, system);

        spec.setReportFormat(ReportFormatEnum.PDF);
        spec.setMaxAllowedRowCountForPdf(10L);
        system.setMaxAllowedRowCountForPdf(100L);
        ReportRowLimitResolver.validateOverrides(spec, system);
        spec.setMaxAllowedRowCountForPdf(200L);
        assertThatThrownBy(() -> ReportRowLimitResolver.validateOverrides(spec, system))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("cannot be greater");
        spec.setMaxAllowedRowCountForPdf(0L);
        assertThatThrownBy(() -> ReportRowLimitResolver.validateOverrides(spec, system))
                .hasMessageContaining("greater than zero");

        ReportSpec xlsx = new ReportSpec();
        xlsx.setReportFormat(ReportFormatEnum.XLSX);
        SystemConfiguration enabled = new SystemConfiguration();
        enabled.setXlsxOverflowMode(List.of(XlsxOverflowMode.MULTIPLE_FILES));
        ReportRowLimitResolver.validateOverrides(xlsx, enabled);
        xlsx.setXlsxOverflowMode(XlsxOverflowMode.MULTIPLE_FILES);
        ReportRowLimitResolver.validateOverrides(xlsx, enabled);
        xlsx.setXlsxOverflowMode(XlsxOverflowMode.CSV_FALLBACK);
        assertThatThrownBy(() -> ReportRowLimitResolver.validateOverrides(xlsx, enabled))
                .hasMessageContaining("not enabled");
        xlsx.setXlsxOverflowMode(null);
        xlsx.setXlsxRowsPerSheetLimit(Long.MAX_VALUE);
        assertThatThrownBy(() -> ReportRowLimitResolver.validateOverrides(xlsx, enabled))
                .hasMessageContaining("Excel sheet limit");
    }

    @Test
    void reportFileNamesAreDerivedFromSpecAndOptionalMerchant() {
        ReportFileNameBuilder builder = new ReportFileNameBuilder(mock(EnvironmentResolver.class));
        ReportSpec spec = new ReportSpec();
        spec.setReportFormat(ReportFormatEnum.CSV);

        assertThat(builder.buildReportFileName(spec, "P")).isEqualTo("Report.csv");
        spec.setReportCode("RC1");
        assertThat(builder.buildReportFileName(spec, "P")).isEqualTo("RC1.csv");
        spec.setOutputFileName("  Daily Sales  ");
        assertThat(builder.buildReportFileName(spec, "P")).isEqualTo("Daily_Sales.csv");
        spec.setReportFormat(ReportFormatEnum.XLSX);
        assertThat(builder.buildReportFileName(spec, "P")).isEqualTo("Daily_Sales.xlsx");
        spec.setReportFormat(ReportFormatEnum.PDF);
        assertThat(builder.buildReportFileName(spec, "P")).isEqualTo("Daily_Sales.pdf");

        spec.setMerchantSpecific(true);
        spec.setMerchantIds(List.of("M 1/x"));
        spec.setExecutionBatchId("B-1");
        for (ReportFormatEnum format : ReportFormatEnum.values()) {
            spec.setReportFormat(format);
            assertThat(builder.buildReportFileName(spec, "P")).startsWith("Daily_Sales_M_1_x_B-1.");
        }
        spec.setExecutionBatchId(" ");
        assertThat(builder.buildReportFileName(spec, "P")).isEqualTo("Daily_Sales_M_1_x.pdf");
        spec.setMerchantIds(List.of());
        assertThat(builder.buildReportFileName(spec, "P")).isEqualTo("Daily_Sales.pdf");
        spec.setReportFormat(null);
        assertThatThrownBy(() -> builder.buildReportFileName(spec, "P")).isInstanceOf(RuntimeException.class);
    }

    @Test
    void mongoDocumentsAreConvertedToPlainMapsWithNormalisedValues() {
        ReportDocumentMapper mapper = new ReportDocumentMapper();
        ObjectId oid = new ObjectId();
        Document doc = new Document("name", "n").append("count", 5L).append("id", oid).append("n", 3)
                .append("when", new Date(0)).append("nothing", null)
                .append("nested", new Document("inner", 1))
                .append("items", List.of(new Document("x", 1), "text", 4L, oid));

        Map<String, Object> out = new LinkedHashMap<>();
        mapper.convertDocument(doc, out);

        assertThat(out.get("name")).isEqualTo("n");
        assertThat(out.get("count")).isEqualTo(5L);
        assertThat(out.get("id")).isEqualTo(oid.toHexString());
        assertThat(out.get("n")).isEqualTo("3");
        assertThat(out.get("when")).isEqualTo("1970-01-01");
        assertThat(out).containsEntry("nothing", null);
        assertThat(out.get("nested")).isEqualTo(Map.of("inner", "1"));
        assertThat((List<?>) out.get("items")).hasSize(4);
        assertThat(((List<?>) out.get("items")).get(0)).isEqualTo(Map.of("x", "1"));
        assertThat(mapper.normalizeValue(null)).isNull();
    }

    @Test
    void csvStreamsAreParsedIntoHeaderKeyedRows() throws IOException {
        Iterator<Map<String, Object>> rows = CsvDataParserUtil
                .parse(new ByteArrayInputStream("a, b ,c\n1,2\n x ,y,z\n".getBytes()));

        Map<String, Object> first = rows.next();
        assertThat(first).containsEntry("a", "1").containsEntry("b", "2").containsEntry("c", null);
        assertThat(rows.next()).containsEntry("a", "x").containsEntry("c", "z");
        assertThat(rows.hasNext()).isFalse();
        assertThat(CsvDataParserUtil.parse(new ByteArrayInputStream(new byte[0])).hasNext()).isFalse();
    }

    @Test
    void csvColumnsAreMappedBackToTheirSourceFields() {
        ReportSpec spec = new ReportSpec();
        Map<String, String> custom = new LinkedHashMap<>();
        custom.put("txnId", "Transaction Id");
        custom.put("amt", "Amount");
        spec.setCustomizedHeaderColumns(custom);
        List<Map<String, Object>> csv = List.of(Map.of("Transaction Id", "t1", "Amount", "5", "Ignored", "x"),
                Map.of("Ignored", "only"));

        Iterator<Map<String, Object>> remapped = CsvDataParserUtil.remapCsvDataToOriginalFields(csv.iterator(), spec);

        assertThat(remapped.next()).isEqualTo(Map.of("txnId", "t1", "amt", "5"));
        assertThat(remapped.hasNext()).isFalse();
        assertThatThrownBy(() -> CsvDataParserUtil.remapCsvDataToOriginalFields(csv.iterator(), new ReportSpec()))
                .isInstanceOf(IllegalStateException.class);
        spec.setCustomizedHeaderColumns(Map.of());
        assertThatThrownBy(() -> CsvDataParserUtil.remapCsvDataToOriginalFields(csv.iterator(), spec))
                .isInstanceOf(IllegalStateException.class);
    }
}
