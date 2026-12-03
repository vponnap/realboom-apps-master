package com.railcab.reports.generation.reportformats.pdf;

import java.math.BigDecimal;
import java.text.DecimalFormat;
import java.util.*;
import java.util.List;

import com.itextpdf.text.*;
import com.railcab.reports.constants.EnumHelper;
import org.springframework.stereotype.Component;

import com.itextpdf.text.pdf.PdfPCell;
import com.itextpdf.text.pdf.PdfPTable;
import com.railcab.reports.constants.EnumHelper.AcquiringType;
import com.railcab.reports.constants.EnumHelper.DeviceChannel;
import com.railcab.reports.constants.EnumHelper.NetworkType;
import com.railcab.reports.constants.EnumHelper.SettlementType;
import com.railcab.reports.constants.EnumHelper.TransactionStatus;
import com.railcab.reports.constants.EnumHelper.TransactionType;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.summary.dto.SummaryHolder;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.TransactionRule;
import com.railcab.reports.util.security.AESUtil;
import com.railcab.reports.util.file.FileWriterUtilHelper;
import com.railcab.reports.util.report.ReportRowFlattener;

import lombok.extern.slf4j.Slf4j;


/**
 * Utility component responsible for building various PDF table bodies using
 * iText.
 * <p>
 * This class generates:
 * <ul>
 * <li>Standard 3-column sample body tables</li>
 * <li>Dynamic data tables based on {@link ReportSpec}</li>
 * <li>Summary tables including counts and amounts per transaction type</li>
 * <li>Detailed Switch Summary tables across network/device/acquirer/settlement
 * combinations</li>
 * </ul>
 *
 * <p>
 * All styling such as fonts, colors, borders, striping, masking, and alignment
 * is derived from {@link TemplateConfig}. AES-based sensitive column masking is
 * supported where applicable.
 * </p>
 *
 * <p>
 * <strong>Thread-Safety Note:</strong> The class uses static helper references
 * for {@link FileWriterUtilHelper} and {@link AESUtil}. These helpers must
 * remain stateless to ensure safe parallel PDF generation.
 * </p>
 */
@Component
@Slf4j
public class PdfBodyBuilder {

    private static final String F_NETWORK = "d0139";
    private static final String F_DEVICE_CHANNEL = "d0140";
    private static final String F_ACQUIRING_TYPE = "d0181";
    private static final String F_SETTLEMENT_TYPE = "d0222";
    private static final String F_TYPE = "d0136";
    private static final String F_STATUS = "d0134";
    final static DecimalFormat AMT = new DecimalFormat("#,##0.00");
    private static FileWriterUtilHelper pdfWriterhelper;
    private static AESUtil aes;

    /**
     * Constructs a PdfBodyBuilder and initializes the static helper reference.
     *
     * @param pdfWriterhelper injected helper used for border styling, color
     *                        mapping, masking, and conversions
     */
    PdfBodyBuilder(FileWriterUtilHelper pdfWriterhelper) {
        PdfBodyBuilder.pdfWriterhelper = (pdfWriterhelper != null) ? pdfWriterhelper : new FileWriterUtilHelper();
    }

    /**
     * Builds a simple 3Ã—3 static PDF table used primarily for testing and template
     * previews.
     * <p>
     * Font family, border style, row striping, and colors are derived from
     * {@link TemplateConfig}.
     * </p>
     *
     * @param document the active iText document to append to
     * @param cfg      user-supplied PDF template configuration
     */
    public void buildBody(Document document, TemplateConfig cfg) {
        PdfPTable table = new PdfPTable(3);
        table.setWidthPercentage(100);
        BaseColor headerBg = BaseColor.WHITE;
        try {
            if (cfg != null && cfg.getHeaderBgColor() != null) {
                headerBg = FileWriterUtilHelper.hexToItextColor(cfg.getHeaderBgColor());
            }
        } catch (Exception ignored) {
        }
        BaseColor borderColor = BaseColor.BLACK;
        try {
            if (cfg != null && cfg.getBorderColor() != null) {
                borderColor = FileWriterUtilHelper.hexToItextColor(cfg.getBorderColor());
            }
        } catch (Exception ignored) {
        }
        BaseColor rowStripColor = null;
        try {
            if (cfg != null && cfg.getRowStripColor() != null) {
                rowStripColor = FileWriterUtilHelper.hexToItextColor(cfg.getRowStripColor());
            }
        } catch (Exception ignored) {
        }
        String borderStyle = (cfg != null && cfg.getBorderStyle() != null) ? cfg.getBorderStyle() : "SOLID";
        Font.FontFamily safeFamily = Font.FontFamily.HELVETICA;
        try {
            if (cfg != null && cfg.getFontFamily() != null) {
                Font.FontFamily mapped = FileWriterUtilHelper.mapFontFamily(cfg.getFontFamily());
                if (mapped != null) safeFamily = mapped;
            }
        } catch (Exception ignored) {
        }
        int safeHeaderFontSize = 10;
        try {
            if (cfg != null && cfg.getHeaderFontSize() != null) safeHeaderFontSize = cfg.getHeaderFontSize();
        } catch (Exception ignored) {
        }
        int safeBodyFontSize = 9;
        try {
            if (cfg != null && cfg.getBodyFontSize() != null) safeBodyFontSize = cfg.getBodyFontSize();
        } catch (Exception ignored) {
        }
        Font headerFont = new Font(safeFamily, safeHeaderFontSize, Font.BOLD);
        Font bodyFont = new Font(safeFamily, safeBodyFontSize, Font.NORMAL);
        for (String h : Arrays.asList("Column A", "Column B", "Column C")) {
            PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
            cell.setBackgroundColor(headerBg);
            pdfWriterhelper.applyBorderStyle(cell, borderStyle, borderColor);
            table.addCell(cell);
        }
        // Body Rows
        for (int i = 0; i < 3; i++) {
            for (int c = 0; c < 3; c++) {
                PdfPCell cell = new PdfPCell(new Phrase("Data " + (i + 1) + "." + (c + 1), bodyFont));
                if (Boolean.TRUE.equals(cfg.getRowStriping()) && i % 2 == 1) cell.setBackgroundColor(rowStripColor);
                pdfWriterhelper.applyBorderStyle(cell, borderStyle, borderColor);
                table.addCell(cell);
            }
        }
        try {
            document.add(table);
        } catch (DocumentException e) {
            e.printStackTrace();
        }
    }

    /**
     * Builds a dynamic data table based on list of row maps and report
     * specifications.
     * <p>
     * The table header is determined from:
     * <ul>
     * <li>{@link ReportSpec#getCustomizedHeaderColumns()}</li>
     * <li>{@link ReportSpec#getHeaderColumns()} (fallback)</li>
     * </ul>
     * A serialized "S.NO" column is automatically prepended. <br>
     * <br>
     * Sensitive fields listed in {@link ReportSpec#getSensitiveColumns()} are
     * masked using AES encryption + PAN masking logic where applicable.
     *
     * @param rows   list of key-value rows returned from DB
     * @param spec   report specification containing headers, sensitivity rules,
     *               etc.
     * @param aesKey AES secret key for sensitive field masking (nullable)
     * @param cfg    PDF styling configuration
     * @return fully styled {@link PdfPTable}
     */
    public static void buildDataTable(Document document, Iterator<Map<String, Object>> rows, ReportSpec spec, String aesKey, TemplateConfig cfg) throws DocumentException {
        if (rows == null) {
            rows = Collections.emptyIterator();
        }
        /* -------- Resolve headers -------- */
        final List<String> dataKeysList = new ArrayList<>();
        final List<String> displayHeaders = new ArrayList<>();
        if (spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty()) {
            dataKeysList.addAll(spec.getCustomizedHeaderColumns().keySet());
            displayHeaders.addAll(spec.getCustomizedHeaderColumns().values());
        } else if (spec.getHeaderColumns() != null && !spec.getHeaderColumns().isEmpty()) {
            dataKeysList.addAll(spec.getHeaderColumns());
            displayHeaders.addAll(spec.getHeaderColumns());
        }
//        dataKeysList.add(0, "S.NO");
//        displayHeaders.add(0, "S.NO");
        final String[] dataKeys = dataKeysList.toArray(new String[0]);
        /* -------- Styles (created ONCE) -------- */
        BaseColor headerBg = FileWriterUtilHelper.hexToItextColor(cfg.getHeaderBgColor());
        BaseColor borderColor = FileWriterUtilHelper.hexToItextColor(cfg.getBorderColor());
        BaseColor rowStripColor = FileWriterUtilHelper.hexToItextColor(cfg.getRowStripColor());
        int headerFontSize = Optional.ofNullable(cfg.getHeaderFontSize()).orElse(ReportsConstants.HEADER_FONT_SIZE);
        int bodyFontSize = Optional.ofNullable(cfg.getBodyFontSize()).orElse(ReportsConstants.BODY_FONT_SIZE);
        String fontFamily = Optional.ofNullable(cfg.getFontFamily()).orElse(ReportsConstants.FONT_FAMILY);
        Font headerFont = FontFactory.getFont(fontFamily, headerFontSize, Font.BOLD);
        Font bodyFont = FontFactory.getFont(fontFamily, bodyFontSize);
        /* -------- Batching -------- */
        final int PDF_BATCH_ROWS = 150;
        long totalCount = 0L;
        BigDecimal totalAmount = BigDecimal.ZERO;
        PdfPTable table = createTable(displayHeaders, headerFont, headerBg, borderColor);
//        int serial = 0;
        int rowInBatch = 0;
        boolean hasData = false;
        while (rows.hasNext()) {
            hasData = true;

//            Map<String, Object> rowMap = rows.next();
            Map<String, Object> rowMap = ReportRowFlattener.flattenRow(rows.next(), "_");
//            serial++;
            rowInBatch++;
            totalCount++;
            boolean striped = rowStripColor != null && (rowInBatch & 1) == 0;
            String amountField = spec != null ? spec.getAmountFieldName() : null;
            // -------- AMOUNT AGGREGATION --------
            // AMOUNT AGGREGATION (safe)
            if (spec.getAmountFieldName() != null) {
                totalAmount = totalAmount.add(FileWriterUtilHelper.safeToBigDecimal(rowMap.get(spec.getAmountFieldName())));
            }
            // S.NO
//            table.addCell(createBodyCell(String.valueOf(serial), bodyFont, striped, rowStripColor, borderColor, Element.ALIGN_CENTER));
            for (int i = 0; i < dataKeys.length; i++) {
                Object val = rowMap.get(dataKeys[i]);
                table.addCell(createBodyCell(FileWriterUtilHelper.stringify(val), bodyFont, striped, rowStripColor, borderColor, Element.ALIGN_LEFT));
            }
            if (rowInBatch == PDF_BATCH_ROWS) {
                document.add(table); // FLUSH
                table = createTable(displayHeaders, headerFont, headerBg, borderColor);
                rowInBatch = 0;
            }
        }
        // flush remaining
//        if (rowInBatch > 0) {
//            document.add(table);
//        }
        if (!hasData) {
            PdfPCell noDataCell = new PdfPCell(new Phrase("No Data Available", bodyFont));
            noDataCell.setColspan(displayHeaders.size());
            noDataCell.setHorizontalAlignment(Element.ALIGN_CENTER);
            table.addCell(noDataCell);
        }

        document.add(table);
        if (cfg.isShowSummary() && spec != null) {
            document.add(Chunk.NEWLINE);
            PdfPTable summary = PdfGenerator.buildSummaryFooter(spec, totalCount, totalAmount, headerFont, bodyFont);
            document.add(summary);
        }
    }

    private static PdfPTable createTable(List<String> headers, Font headerFont, BaseColor headerBg, BaseColor borderColor) {
        PdfPTable table = new PdfPTable(headers.size());
        table.setWidthPercentage(100);
        table.setHeaderRows(1);
        for (String h : headers) {
            PdfPCell cell = new PdfPCell(new Phrase(h, headerFont));
            cell.setHorizontalAlignment(Element.ALIGN_CENTER);
            cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
            cell.setBackgroundColor(headerBg);
            cell.setBorderColor(borderColor);
            cell.setPadding(5f);
            table.addCell(cell);
        }
        return table;
    }

    private static PdfPCell createBodyCell(String value, Font font, boolean striped, BaseColor stripColor, BaseColor borderColor, int align) {
        PdfPCell cell = new PdfPCell(new Phrase(value != null ? value : "", font));
        cell.setHorizontalAlignment(align);
        cell.setVerticalAlignment(Element.ALIGN_MIDDLE);
        cell.setBackgroundColor(striped ? stripColor : BaseColor.WHITE);
        cell.setBorderColor(borderColor);
        cell.setPadding(5f);
        return cell;
    }

    private static int writePdfRow(PdfPTable table, int serial, BaseColor rowStrip, Font bodyFont, DecimalFormat AMT, String network, String device, String acquiring, String settlement, TransactionType txn, SummaryHolder sh) {
        boolean striped = rowStrip != null && serial % 2 == 0;
        BaseColor bg = striped ? rowStrip : BaseColor.WHITE;
        long failedCount = sh.totalCount - sh.approvedCount;
        BigDecimal failedAmount = sh.totalAmount.subtract(sh.approvedAmount);
        String printableTxnType = txn == TransactionType.AUTH ? "PURCHASE" : txn.name();
        FileWriterUtilHelper.addCell(table, String.valueOf(serial++), bodyFont, Element.ALIGN_CENTER, bg);
        FileWriterUtilHelper.addCell(table, network, bodyFont, Element.ALIGN_CENTER, bg);
        FileWriterUtilHelper.addCell(table, device, bodyFont, Element.ALIGN_CENTER, bg);
        FileWriterUtilHelper.addCell(table, acquiring, bodyFont, Element.ALIGN_CENTER, bg);
        FileWriterUtilHelper.addCell(table, settlement, bodyFont, Element.ALIGN_CENTER, bg);
        FileWriterUtilHelper.addCell(table, printableTxnType, bodyFont, Element.ALIGN_CENTER, bg);
        FileWriterUtilHelper.addCell(table, String.valueOf(sh.approvedCount), bodyFont, Element.ALIGN_RIGHT, bg);
        FileWriterUtilHelper.addCell(table, AMT.format(sh.approvedAmount), bodyFont, Element.ALIGN_RIGHT, bg);
        FileWriterUtilHelper.addCell(table, String.valueOf(failedCount), bodyFont, Element.ALIGN_RIGHT, bg);
        FileWriterUtilHelper.addCell(table, AMT.format(failedAmount), bodyFont, Element.ALIGN_RIGHT, bg);
        FileWriterUtilHelper.addCell(table, String.valueOf(sh.totalCount), bodyFont, Element.ALIGN_RIGHT, bg);
        FileWriterUtilHelper.addCell(table, AMT.format(sh.totalAmount), bodyFont, Element.ALIGN_RIGHT, bg);
        return serial;
    }
}
