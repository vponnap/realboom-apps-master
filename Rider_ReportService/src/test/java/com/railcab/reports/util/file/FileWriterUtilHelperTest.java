package com.railcab.reports.util.file;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.StringWriter;
import java.math.BigDecimal;
import java.nio.file.Files;
import java.nio.file.Path;
import java.text.DecimalFormat;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Arrays;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import org.apache.commons.csv.CSVFormat;
import org.apache.commons.csv.CSVPrinter;
import org.apache.poi.ss.usermodel.CellType;
import org.apache.poi.ss.usermodel.Row;
import org.apache.poi.xssf.usermodel.XSSFSheet;
import org.apache.poi.xssf.usermodel.XSSFWorkbook;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Font;
import com.itextpdf.text.PageSize;
import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.railcab.reports.constants.EnumHelper.NetworkType;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.EnumHelper.SummaryTxnType;
import com.railcab.reports.constants.EnumHelper.TransactionStatus;
import com.railcab.reports.constants.EnumHelper.TransactionType;
import com.railcab.reports.generation.reportformats.xlsx.style.XlsxStyleBundle;
import com.railcab.reports.generation.storage.file.model.FileUploadMetadata;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

class FileWriterUtilHelperTest {

    private final FileWriterUtilHelper helper = new FileWriterUtilHelper();

    @Test
    void cellsAreWrittenWithTheStyleMatchingTheirType() throws Exception {
        try (XSSFWorkbook wb = new XSSFWorkbook()) {
            XlsxStyleBundle styles = new XlsxStyleBundle(wb.createCellStyle(), wb.createCellStyle(), wb.createCellStyle(),
                    wb.createCellStyle(), wb.createCellStyle(), wb.createCellStyle());
            XSSFSheet sheet = wb.createSheet("s");
            Row row = sheet.createRow(0);

            FileWriterUtilHelper.writeCell(row, 0, null, styles, false);
            FileWriterUtilHelper.writeCell(row, 1, 12.5, styles, true);
            FileWriterUtilHelper.writeCell(row, 2, LocalDate.of(2025, 1, 2), styles, false);
            FileWriterUtilHelper.writeCell(row, 3, LocalDateTime.of(2025, 1, 2, 3, 4), styles, false);
            FileWriterUtilHelper.writeCell(row, 4, "123456789012345", styles, false);
            FileWriterUtilHelper.writeCell(row, 5, 7, styles, false);
            FileWriterUtilHelper.writeCell(row, 6, "text", styles, false);

            assertThat(row.getCell(0).getStringCellValue()).isEmpty();
            assertThat(row.getCell(1).getNumericCellValue()).isEqualTo(12.5);
            assertThat(row.getCell(1).getCellStyle()).isEqualTo(styles.money());
            assertThat(row.getCell(2).getCellStyle()).isEqualTo(styles.date());
            assertThat(row.getCell(3).getCellStyle()).isEqualTo(styles.dateTime());
            assertThat(row.getCell(4).getCellType()).isEqualTo(CellType.STRING);
            assertThat(row.getCell(4).getStringCellValue()).isEqualTo("123456789012345");
            assertThat(row.getCell(5).getNumericCellValue()).isEqualTo(7);
            assertThat(row.getCell(6).getStringCellValue()).isEqualTo("text");

            FileWriterUtilHelper.autoFit(sheet, 7, templateWithAutoFit(true));
            FileWriterUtilHelper.autoFit(sheet, 7, templateWithAutoFit(false));
        }
    }

    private static TemplateConfig templateWithAutoFit(boolean on) {
        TemplateConfig cfg = new TemplateConfig();
        cfg.setAutoFitColumns(on);
        return cfg;
    }

    @Test
    void panAndUpiValuesAreMasked() {
        assertThat(FileWriterUtilHelper.maskedPan(null)).isEmpty();
        assertThat(FileWriterUtilHelper.maskedPan("")).isEmpty();
        assertThat(FileWriterUtilHelper.maskedPan("4111111111111111")).isEqualTo("411111******1111");
        assertThat(FileWriterUtilHelper.maskedPan("bob@upi")).isEqualTo("bo******@upi");
        assertThat(FileWriterUtilHelper.maskedPan("b@upi")).isEqualTo("b******@upi");
        assertThat(FileWriterUtilHelper.maskedPan("a@b@c")).isEqualTo("a@b@c");
        assertThat(FileWriterUtilHelper.maskedPan("plain")).isEqualTo("plain");
    }

    @Test
    void headersAndKeysPreferCustomisedColumns() {
        ReportSpec spec = new ReportSpec();
        assertThat(FileWriterUtilHelper.resolveHeaders(null)).isEmpty();
        assertThat(FileWriterUtilHelper.resolveDataKeys(null)).isEmpty();
        assertThat(FileWriterUtilHelper.resolveHeaders(spec)).isEmpty();
        assertThat(FileWriterUtilHelper.resolveDataKeys(spec)).isEmpty();

        spec.setHeaderColumns(List.of("a", "b"));
        assertThat(FileWriterUtilHelper.resolveHeaders(spec)).containsExactly("a", "b");
        assertThat(FileWriterUtilHelper.resolveDataKeys(spec)).containsExactly("a", "b");

        Map<String, String> custom = new LinkedHashMap<>();
        custom.put("k1", "Label 1");
        custom.put("k2", "Label 2");
        spec.setCustomizedHeaderColumns(custom);
        assertThat(FileWriterUtilHelper.resolveHeaders(spec)).containsExactly("Label 1", "Label 2");
        assertThat(FileWriterUtilHelper.resolveDataKeys(spec)).containsExactly("k1", "k2");
        assertThat(FileWriterUtilHelper.buildHeaders()).isNotEmpty();
    }

    @Test
    void conversionsAreNullSafe() {
        assertThat(FileWriterUtilHelper.toBD(null)).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.toBD("1.5")).isEqualByComparingTo("1.5");
        assertThat(FileWriterUtilHelper.toBD("x")).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.equalsIgnoreCase((Object) "A", "a")).isTrue();
        assertThat(FileWriterUtilHelper.equalsIgnoreCase((Object) null, "a")).isFalse();
        assertThat(FileWriterUtilHelper.equalsIgnoreCase((Object) "a", null)).isFalse();
        assertThat(FileWriterUtilHelper.asStr(null)).isEmpty();
        assertThat(FileWriterUtilHelper.asStr(5)).isEqualTo("5");
        assertThat(FileWriterUtilHelper.nonNull(null)).isEmpty();
        assertThat(FileWriterUtilHelper.nonNull("x")).isEqualTo("x");
        assertThat(FileWriterUtilHelper.toBigDecimal(null)).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.toBigDecimal(new BigDecimal("2"))).isEqualByComparingTo("2");
        assertThat(FileWriterUtilHelper.toBigDecimal(3)).isEqualByComparingTo("3");
        assertThat(FileWriterUtilHelper.toBigDecimal(" 1,234.5 ")).isEqualByComparingTo("1234.5");
        assertThat(FileWriterUtilHelper.toBigDecimal(" ")).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.toBigDecimal("abc")).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.safeToBigDecimal(null)).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.safeToBigDecimal(new BigDecimal("4"))).isEqualByComparingTo("4");
        assertThat(FileWriterUtilHelper.safeToBigDecimal(2.5)).isEqualByComparingTo("2.5");
        assertThat(FileWriterUtilHelper.safeToBigDecimal(" ")).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.safeToBigDecimal("7")).isEqualByComparingTo("7");
        assertThat(FileWriterUtilHelper.safeToBigDecimal("bad")).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.humanize(null)).isEmpty();
        assertThat(FileWriterUtilHelper.humanize(" ")).isEmpty();
        assertThat(FileWriterUtilHelper.humanize("ENUM_NAME_STYLE")).isEqualTo("Enum name style");
        assertThat(FileWriterUtilHelper.safeEnum(NetworkType.class, null)).isNull();
        assertThat(FileWriterUtilHelper.safeEnum(NetworkType.class, " visa ")).isEqualTo(NetworkType.VISA);
        assertThat(FileWriterUtilHelper.safeEnum(NetworkType.class, "nope")).isNull();
        assertThat(FileWriterUtilHelper.indexOf(NetworkType.values(), NetworkType.MC)).isEqualTo(1);
        assertThat(FileWriterUtilHelper.indexOf(new NetworkType[0], NetworkType.MC)).isEqualTo(-1);
        assertThat(FileWriterUtilHelper.firstNonNull(null, "a", "b")).isEqualTo("a");
        assertThat(FileWriterUtilHelper.firstNonNull((Object) null)).isNull();
    }

    @Test
    void pdfStylingHelpersMapNamesWithSafeDefaults() {
        assertThat(FileWriterUtilHelper.mapFontFamily(null)).isEqualTo(Font.FontFamily.HELVETICA);
        assertThat(FileWriterUtilHelper.mapFontFamily("courier")).isEqualTo(Font.FontFamily.COURIER);
        assertThat(FileWriterUtilHelper.mapFontFamily("helvetica")).isEqualTo(Font.FontFamily.HELVETICA);
        assertThat(FileWriterUtilHelper.mapFontFamily("times_roman")).isEqualTo(Font.FontFamily.TIMES_ROMAN);
        assertThat(FileWriterUtilHelper.mapFontFamily("symbol")).isEqualTo(Font.FontFamily.SYMBOL);
        assertThat(FileWriterUtilHelper.mapFontFamily("zapfdingbats")).isEqualTo(Font.FontFamily.ZAPFDINGBATS);
        assertThat(FileWriterUtilHelper.mapFontFamily("comic")).isEqualTo(Font.FontFamily.HELVETICA);

        Map<String, com.itextpdf.text.Rectangle> sizes = new HashMap<>();
        sizes.put("letter", PageSize.LETTER);
        sizes.put("legal", PageSize.LEGAL);
        sizes.put("a0", PageSize.A0);
        sizes.put("a1", PageSize.A1);
        sizes.put("a2", PageSize.A2);
        sizes.put("a3", PageSize.A3);
        sizes.put("a4", PageSize.A4);
        sizes.put("a5", PageSize.A5);
        sizes.put("a6", PageSize.A6);
        sizes.put("b0", PageSize.B0);
        sizes.put("b1", PageSize.B1);
        sizes.put("b2", PageSize.B2);
        sizes.put("b3", PageSize.B3);
        sizes.put("b4", PageSize.B4);
        sizes.put("b5", PageSize.B5);
        sizes.put("tabloid", PageSize.TABLOID);
        sizes.put("ledger", PageSize.LEDGER);
        sizes.put("weird", PageSize.A4);
        sizes.forEach((name, expected) -> assertThat(FileWriterUtilHelper.mapPageSize(name)).isEqualTo(expected));

        assertThat(FileWriterUtilHelper.hexToItextColor(null)).isEqualTo(BaseColor.BLACK);
        assertThat(FileWriterUtilHelper.hexToItextColor("red")).isEqualTo(BaseColor.BLACK);
        BaseColor color = FileWriterUtilHelper.hexToItextColor("#FF00AA");
        assertThat(color.getRed()).isEqualTo(255);
        assertThat(color.getGreen()).isZero();
        assertThat(color.getBlue()).isEqualTo(170);
    }

    @Test
    void borderStylesApplyAndFallBackToBoxes() {
        BaseColor border = BaseColor.RED;
        for (String style : List.of("none", "solid", "dotted", "dashed", "double", "groove", "ridge", "inset", "outset",
                "unknown")) {
            PdfPCell cell = new PdfPCell();
            helper.applyBorderStyle(cell, style, border);
            assertThat(cell.getBorder()).isEqualTo(style.equals("none") ? com.itextpdf.text.Rectangle.NO_BORDER
                    : com.itextpdf.text.Rectangle.BOX);
            assertThat(cell.getBorderColor()).isEqualTo(border);
        }
    }

    @Test
    void pdfTablesReceiveStyledCells() {
        PdfPTable table = new PdfPTable(2);
        Font font = new Font();

        FileWriterUtilHelper.addSummaryRow(table, "k", null, font, font);
        FileWriterUtilHelper.addCell(table, null, font, 1, null);
        FileWriterUtilHelper.addCell(table, "x", font, 2, BaseColor.GRAY);
        FileWriterUtilHelper.addCell(table, "y", font, true, BaseColor.BLACK, BaseColor.LIGHT_GRAY);
        FileWriterUtilHelper.addCellRight(table, "z", font, false, BaseColor.BLACK, BaseColor.LIGHT_GRAY);

        assertThat(table.getRows()).hasSize(3);
    }

    @Test
    void logoBytesAreEmptyWhenTheFileIsMissing(@TempDir Path dir) throws IOException {
        FileUploadMetadata none = new FileUploadMetadata();
        FileUploadMetadata missing = new FileUploadMetadata();
        missing.setFilePath(dir.resolve("none.png").toString());
        Path logo = Files.write(dir.resolve("logo.png"), new byte[] { 1, 2, 3 });
        FileUploadMetadata present = new FileUploadMetadata();
        present.setFilePath(logo.toString());

        assertThat(helper.getLogoBytes(none)).isEmpty();
        assertThat(helper.getLogoBytes(missing)).isEmpty();
        assertThat(helper.getLogoBytes(present)).containsExactly(1, 2, 3);
    }

    @Test
    void stringifyFormatsEachSupportedType() {
        LocalDateTime midnight = LocalDate.of(2025, 3, 4).atStartOfDay();
        LocalDateTime noon = LocalDateTime.of(2025, 3, 4, 12, 30, 15);
        Date date = Date.from(midnight.atZone(java.time.ZoneId.systemDefault()).toInstant());
        Date dateTime = Date.from(noon.atZone(java.time.ZoneId.systemDefault()).toInstant());

        assertThat(FileWriterUtilHelper.stringify(null)).isEmpty();
        assertThat(FileWriterUtilHelper.stringify("s")).isEqualTo("s");
        assertThat(FileWriterUtilHelper.stringify(new BigDecimal("1E+2"))).isEqualTo("100");
        assertThat(FileWriterUtilHelper.stringify(5)).isEqualTo("5");
        assertThat(FileWriterUtilHelper.stringify(LocalDate.of(2025, 3, 4))).isEqualTo("2025-03-04");
        assertThat(FileWriterUtilHelper.stringify(midnight)).isEqualTo("2025-03-04");
        assertThat(FileWriterUtilHelper.stringify(noon)).contains("2025").contains("12");
        assertThat(FileWriterUtilHelper.stringify(date)).isEqualTo("2025-03-04");
        assertThat(FileWriterUtilHelper.stringify(dateTime)).contains("2025");
        assertThat(FileWriterUtilHelper.stringify(new StringBuilder("sb").append(1).length())).isEqualTo("3");
        assertThat(FileWriterUtilHelper.stringify(List.of(1))).isEqualTo("[1]");

        DateTimeFormatter dmy = DateTimeFormatter.ofPattern("dd/MM/yyyy");
        DecimalFormat money = new DecimalFormat("0.00");
        Instant instant = noon.atZone(java.time.ZoneId.systemDefault()).toInstant();
        Instant instantMidnight = midnight.atZone(java.time.ZoneId.systemDefault()).toInstant();
        assertThat(FileWriterUtilHelper.stringify(null, dmy, money)).isEmpty();
        assertThat(FileWriterUtilHelper.stringify("2025-03-04T10:00", dmy, money)).isEqualTo("2025-03-04");
        assertThat(FileWriterUtilHelper.stringify("2025-3-4T10", dmy, money)).isEqualTo("2025-3-4T10");
        assertThat(FileWriterUtilHelper.stringify("plain", dmy, money)).isEqualTo("plain");
        assertThat(FileWriterUtilHelper.stringify(new BigDecimal("2.50"), dmy, money)).isEqualTo("2.50");
        assertThat(FileWriterUtilHelper.stringify(9, dmy, money)).isEqualTo("9");
        assertThat(FileWriterUtilHelper.stringify(LocalDate.of(2025, 3, 4), dmy, money)).isEqualTo("04/03/2025");
        assertThat(FileWriterUtilHelper.stringify(midnight, dmy, money)).isEqualTo("04/03/2025");
        assertThat(FileWriterUtilHelper.stringify(noon, dmy, money)).contains("2025");
        assertThat(FileWriterUtilHelper.stringify(instantMidnight, dmy, money)).isEqualTo("04/03/2025");
        assertThat(FileWriterUtilHelper.stringify(instant, dmy, money)).contains("2025");
        assertThat(FileWriterUtilHelper.stringify(date, dmy, money)).isEqualTo("04/03/2025");
        assertThat(FileWriterUtilHelper.stringify(dateTime, dmy, money)).contains("2025");
        assertThat(FileWriterUtilHelper.stringify(List.of(2), dmy, money)).isEqualTo("[2]");
    }

    private static Map<String, Object> txn(String network, String type, String status, Object amount) {
        Map<String, Object> m = new HashMap<>();
        m.put("d0139", network);
        m.put("d0136", type);
        m.put("d0134", status);
        m.put("d004", amount);
        return m;
    }

    @Test
    void amountsAndCountsFilterByNetworkTypeAndStatus() {
        List<Map<String, Object>> rows = List.of(txn("VISA", "AUTH", "APPROVED", "1,000.50"),
                txn("visa", "REFUND", "REFUNDED", 5), txn("MC", "AUTH", "APPROVED", 7),
                txn("VISA", "AUTH", "DECLINED", 3));
        List<TransactionType> auth = List.of(TransactionType.AUTH);
        List<TransactionStatus> approved = List.of(TransactionStatus.APPROVED);

        assertThat(FileWriterUtilHelper.getAmount(null, NetworkType.VISA, auth, approved)).isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.getAmount(List.of(), NetworkType.VISA, auth, approved))
                .isEqualTo(BigDecimal.ZERO);
        assertThat(FileWriterUtilHelper.getAmount(rows, NetworkType.VISA, auth, approved)).isEqualByComparingTo("1000.50");
        assertThat(FileWriterUtilHelper.getAmount(rows, NetworkType.VISA, null, null)).isEqualByComparingTo("1008.50");
        assertThat(FileWriterUtilHelper.getCount(rows, NetworkType.VISA, null, null)).isEqualTo(3);
        assertThat(FileWriterUtilHelper.getCount(rows, NetworkType.VISA, auth, null)).isEqualTo(2);
        assertThat(FileWriterUtilHelper.getCount(rows, NetworkType.VISA, auth, approved)).isEqualTo(1);
        assertThat(FileWriterUtilHelper.containsIgnoreCase(null, "x")).isFalse();
        assertThat(FileWriterUtilHelper.containsIgnoreCase(auth, "auth")).isTrue();
        assertThat(FileWriterUtilHelper.containsIgnoreCase(auth, "refund")).isFalse();
        assertThat(FileWriterUtilHelper.equalsIgnoreCase("a", "A")).isTrue();
    }

    @Test
    void transactionTypesAreLabelledAndMappedToStatuses() {
        assertThat(FileWriterUtilHelper.getTxnType(null)).isNull();
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.AUTH)).isEqualTo("PURCHASE");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.INCREMENTAL_PREAUTH)).isEqualTo("INCREMENTAL PREAUTH");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.PREAUTHCOMPLETION)).isEqualTo("PREAUTH COMPLETION");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.REFUND)).isEqualTo("REFUND");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.REVERSAL)).isEqualTo("REVERSAL");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.REVERSAL_TIMED_OUT)).isEqualTo("REVERSAL TIMEDOUT");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.PREAUTH)).isEqualTo("PREAUTH");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.PREAUTHCANCELLATION))
                .isEqualTo("PREAUTH CANCELLATION");
        assertThat(FileWriterUtilHelper.getTxnType(TransactionType.VOID)).isNull();

        assertThat(FileWriterUtilHelper.getStatusForTxnType(null)).isNull();
        assertThat(FileWriterUtilHelper.getStatusForTxnType("purchase")).containsExactly(TransactionStatus.APPROVED);
        assertThat(FileWriterUtilHelper.getStatusForTxnType("refund")).containsExactly(TransactionStatus.REFUNDED);
        assertThat(FileWriterUtilHelper.getStatusForTxnType("reversal")).containsExactly(TransactionStatus.REVERSED);
        assertThat(FileWriterUtilHelper.getStatusForTxnType("reversal timedout"))
                .containsExactly(TransactionStatus.REVERSED);
        assertThat(FileWriterUtilHelper.getStatusForTxnType("preauth")).containsExactly(TransactionStatus.APPROVED);
        assertThat(FileWriterUtilHelper.getStatusForTxnType("preauth completion"))
                .containsExactly(TransactionStatus.APPROVED);
        assertThat(FileWriterUtilHelper.getStatusForTxnType("incremental preauth"))
                .containsExactly(TransactionStatus.APPROVED);
        assertThat(FileWriterUtilHelper.getStatusForTxnType("other")).isNull();
    }

    @Test
    void summaryRulesClassifyTransactions() {
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.APPROVED, TransactionType.AUTH)).isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.APPROVED, TransactionType.PREAUTH)).isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.APPROVED, TransactionType.PREAUTHCOMPLETION))
                .isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.APPROVED, TransactionType.INCREMENTAL_PREAUTH))
                .isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.APPROVED, TransactionType.REFUND)).isFalse();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.REVERSED, TransactionType.REVERSAL)).isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.REVERSED, TransactionType.REVERSAL_TIMED_OUT))
                .isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.REVERSED, TransactionType.PREAUTHCANCELLATION))
                .isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.REVERSED, TransactionType.AUTH)).isFalse();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.REFUNDED, TransactionType.REFUND)).isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.INITIATED, TransactionType.REFUND)).isTrue();
        assertThat(FileWriterUtilHelper.isApprovedForSummary(TransactionStatus.DECLINED, TransactionType.AUTH)).isFalse();

        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.AUTH, TransactionStatus.INITIATED,
                NetworkType.UPI_NPCI)).isNull();
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.AUTH, TransactionStatus.APPROVED,
                NetworkType.VISA)).isEqualTo(SummaryTxnType.PURCHASE);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.INCREMENTAL_PREAUTH,
                TransactionStatus.APPROVED, NetworkType.VISA)).isEqualTo(SummaryTxnType.PURCHASE);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.PREAUTHCOMPLETION,
                TransactionStatus.APPROVED, NetworkType.VISA)).isEqualTo(SummaryTxnType.PURCHASE);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.REVERSAL_TIMED_OUT,
                TransactionStatus.DECLINED, NetworkType.VISA)).isEqualTo(SummaryTxnType.PURCHASE);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.REFUND, TransactionStatus.REFUNDED,
                NetworkType.MC)).isEqualTo(SummaryTxnType.REFUND);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.REFUND, TransactionStatus.INITIATED,
                NetworkType.MC)).isEqualTo(SummaryTxnType.REFUND);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.REVERSAL, TransactionStatus.REVERSED,
                NetworkType.MC)).isEqualTo(SummaryTxnType.REVERSAL);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.REVERSAL_TIMED_OUT,
                TransactionStatus.REVERSED, NetworkType.MC)).isEqualTo(SummaryTxnType.REVERSAL);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.VOID, TransactionStatus.VOIDED,
                NetworkType.MC)).isEqualTo(SummaryTxnType.VOID);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.PREAUTH, TransactionStatus.EXPIRED,
                NetworkType.MC)).isEqualTo(SummaryTxnType.PREAUTH);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.PREAUTHCANCELLATION,
                TransactionStatus.APPROVED, NetworkType.MC)).isEqualTo(SummaryTxnType.PREAUTH);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.AUTH, TransactionStatus.DECLINED,
                NetworkType.MC)).isEqualTo(SummaryTxnType.REJECT);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.AUTH, TransactionStatus.REQUEST,
                NetworkType.MC)).isEqualTo(SummaryTxnType.REJECT);
        assertThat(FileWriterUtilHelper.resolveSwitchTxnType(TransactionType.AUTH, TransactionStatus.COMPLETED,
                NetworkType.MC)).isNull();
    }

    @Test
    void rowFieldsAreExtractedAndNormalised() {
        Map<String, Object> row = txn("VISA_X", "AUTH", "APPROVED", null);
        ReportSpec spec = new ReportSpec();
        spec.setAmountFieldName("amt");
        row.put("txnAmount", 9);

        assertThat(FileWriterUtilHelper.extractRawTxnType(row)).isEqualTo("AUTH");
        assertThat(FileWriterUtilHelper.extractStatus(row)).isEqualTo("APPROVED");
        assertThat(FileWriterUtilHelper.extractNetwork(row)).isEqualTo("VISA_X");
        row.put("d004", 4);
        assertThat(FileWriterUtilHelper.extractAmount(row, spec)).isEqualTo(4);
        row.put("amt", 8);
        assertThat(FileWriterUtilHelper.extractAmount(row, spec)).isEqualTo(8);

        assertThat(FileWriterUtilHelper.normalizeRawType(null)).isNull();
        assertThat(FileWriterUtilHelper.normalizeRawType("AUTH")).isEqualTo(TransactionType.AUTH);
        assertThat(FileWriterUtilHelper.normalizeRawType("zzz")).isNull();
        assertThat(FileWriterUtilHelper.normalizeStatus(null)).isNull();
        assertThat(FileWriterUtilHelper.normalizeStatus("FAILED")).isEqualTo(TransactionStatus.FAILED);
        assertThat(FileWriterUtilHelper.normalizeStatus("zzz")).isNull();
        assertThat(FileWriterUtilHelper.normalizeNetwork(null)).isNull();
        assertThat(FileWriterUtilHelper.normalizeNetwork("VISA_CREDIT")).isEqualTo(NetworkType.VISA);
        assertThat(FileWriterUtilHelper.normalizeNetwork("MC_X")).isEqualTo(NetworkType.MC);
        assertThat(FileWriterUtilHelper.normalizeNetwork("RUPAY1")).isEqualTo(NetworkType.RUPAY);
        assertThat(FileWriterUtilHelper.normalizeNetwork("UPI_NPCI")).isEqualTo(NetworkType.UPI_NPCI);
        assertThat(FileWriterUtilHelper.normalizeNetwork("OTHER")).isNull();
    }

    private static String csvOf(CsvAction action) throws IOException {
        StringWriter out = new StringWriter();
        try (CSVPrinter csv = new CSVPrinter(out, CSVFormat.DEFAULT)) {
            action.run(csv);
        }
        return out.toString();
    }

    private interface CsvAction {
        void run(CSVPrinter csv) throws IOException;
    }

    @Test
    void csvSummaryFootersListOnlyConfiguredAmountColumns() throws IOException {
        ReportSpec general = new ReportSpec();
        general.setReportType(ReportTypeEnum.GENERAL);
        general.setAmountFieldName("a");
        general.setMdrAmountFieldName("m");
        general.setGstAmountFieldName("g");
        general.setNetAmountFieldName("n");
        general.setNetPayableAmountFieldName("p");
        ReportSpec bare = new ReportSpec();
        bare.setReportType(ReportTypeEnum.GENERAL);
        ReportSpec summary = new ReportSpec();
        summary.setReportType(ReportTypeEnum.SUMMARY);

        String full = csvOf(csv -> FileWriterUtilHelper.writeSummaryFooter(csv, general, 3, new BigDecimal("10"), null,
                new BigDecimal("1"), new BigDecimal("2"), new BigDecimal("3")));
        String minimal = csvOf(csv -> FileWriterUtilHelper.writeSummaryFooter(csv, bare, 1, null, null, null, null, null));
        String none = csvOf(csv -> FileWriterUtilHelper.writeSummaryFooter(csv, summary, 1, null, null, null, null, null));

        assertThat(full.lines().count()).isGreaterThan(minimal.lines().count());
        assertThat(full).contains("10").contains("0");
        assertThat(minimal).contains("1");
        assertThat(none.trim()).isEmpty();
    }

    @Test
    void csvSummaryHeadersDescribeTheReportingPeriod() throws IOException {
        for (ReportFrequencyEnum frequency : Arrays.asList(null, ReportFrequencyEnum.DAILY, ReportFrequencyEnum.WEEKLY,
                ReportFrequencyEnum.MONTHLY, ReportFrequencyEnum.CUSTOM)) {
            ReportSpec spec = new ReportSpec();
            spec.setReportFrequency(frequency);

            String csv = csvOf(c -> FileWriterUtilHelper.writeSummary(c, spec, "report.csv"));

            assertThat(csv).contains("report.csv");
            if (frequency != null) {
                assertThat(csv).contains(frequency.name());
            }
        }
    }
}
