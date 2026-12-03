package com.railcab.reports.generation.reportformats.pdf;

import java.io.ByteArrayOutputStream;
import java.io.OutputStream;
import java.math.BigDecimal;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.Collections;
import java.util.Iterator;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

import com.railcab.reports.generation.storage.s3.S3Service;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import com.itextpdf.text.Chunk;
import com.itextpdf.text.Document;
import com.itextpdf.text.Font;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.PdfPTable;
import com.itextpdf.text.pdf.PdfWriter;
import com.railcab.reports.constants.EnumHelper.ReportFrequencyEnum;
import com.railcab.reports.constants.EnumHelper.ReportTypeEnum;
import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.generation.reportformats.pdf.exception.PdfRenderingException;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.setup.templateconfig.repository.TemplateConfigRepository;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.util.file.FileWriterUtilHelper;

import lombok.extern.slf4j.Slf4j;

/**
 * Service responsible for generating PDF reports using iText.
 * <p>
 * Supports all report types defined in {@link ReportTypeEnum}, including:
 * <ul>
 * <li>GENERAL — tabular listing with optional sensitive-column masking</li>
 * <li>SUMMARY — network-based aggregated summary</li>
 * <li>DETAILED_SUMMARY — switch-level multi-dimension summary</li>
 * </ul>
 *
 * <p>
 * The generator applies template-driven configuration from
 * {@link TemplateConfig}, including page size, orientation, margins, fonts,
 * watermarks, headers/footers, striping, and colors.
 *
 * <p>
 * The PDF layout uses:
 * <ul>
 * <li>{@link PdfFooterBuilder} — for page-level header/footer rendering</li>
 * <li>{@link PdfBodyBuilder} — for table creation (data, summary,
 * detailed)</li>
 * </ul>
 *
 * <p>
 * This class is fully stateless and may be invoked concurrently by schedulers,
 * instant-report APIs, and background batch jobs.
 */
@Service
@Slf4j
public class PdfGenerator {

    private final S3Service s3Service;
    private final TemplateConfigRepository templateConfigRepository;

    public PdfGenerator(S3Service s3Service, TemplateConfigRepository templateConfigRepository) {
        this.s3Service = s3Service;
        this.templateConfigRepository = templateConfigRepository;
    }

    @Value("${file.s3.region}")
    private String region;

    @Value("${file.s3.bucket}")
    private String bucketName;

    @Value("${file.s3.access-key}")
    private String accessKey;

    @Value("${file.s3.secret-key}")
    private String secretKey;

    @Value("${file.s3.bucketPath}")
    private String bucketPath;

    /**
     * Generates a PDF document based on the provided template configuration, report
     * specification, and incoming data rows.
     *
     * <p>
     * This method supports three major report types:
     * <ul>
     * <li>{@link ReportTypeEnum#GENERAL} – row-wise listing with optional S.NO,
     * header mapping, masking</li>
     * <li>{@link ReportTypeEnum#SUMMARY} – network-based grouped totals
     * (count/amount)</li>
     * <li>{@link ReportTypeEnum#DETAILED_SUMMARY} – multi-dimensional switch
     * summary across network, device-channel, acquiring type, settlement type,
     * transaction type</li>
     * </ul>
     *
     * <p>
     * <b>Key Features:</b>
     * <ul>
     * <li>Reads iterator input and converts it into an in-memory row list</li>
     * <li>Computes total count and total amount (if configured)</li>
     * <li>Applies template-driven page setup (A4, margins, fonts, orientation)</li>
     * <li>Attaches a {@link PdfFooterBuilder} to render
     * header/footer/watermark</li>
     * <li>Renders summary block (Report Name, Frequency, Date ranges, Totals)</li>
     * <li>Builds and injects the proper table using {@link PdfBodyBuilder}</li>
     * <li>Returns a PDF as a byte array for API download or S3 upload</li>
     * </ul>
     *
     * @param cfg    the template configuration governing styling, fonts, margins,
     *               logo, watermark, header/footer visibility, striping, etc. Must
     *               not be {@code null}.
     * @param spec   report specification describing report type, header mappings,
     *               sensitive columns, date/amount fields, frequency, rules, etc.
     * @param docs   iterator of row maps representing the raw data for rendering.
     *               Keys must match headerColumns or customizedHeaderColumns.
     * @param aesKey key used for decrypting and masking sensitive fields. May be
     *               null.
     * @return a byte array representing the final generated PDF document
     * @throws NullPointerException  if {@code cfg} is null
     * @throws PdfRenderingException if PDF creation fails at any stage
     *                               its used for Template Preview
     */
    @SuppressWarnings("unused")
    public byte[] generatePdfGeneric(TemplateConfig cfg, Iterator<Map<String, Object>> docs, ReportSpec spec, String aesKey) {
        String templateName = (spec != null) ? spec.getTemplateCode() : cfg.getTemplateCode();
        log.info(ReportsConstants.LOG_PDF_TEMPLATE_NAME, templateName);
        if (cfg == null) {
            cfg = templateConfigRepository.findByTemplateCode(spec.getTemplateCode()).orElse(null);
            log.info(ReportsConstants.LOG_PDF_TEMPLATE_DB, cfg);
        } else {
            log.info(ReportsConstants.LOG_PDF_TEMPLATE_PROVIDED, cfg);
        }
        if (cfg == null) {
            throw new IllegalStateException(ReportsConstants.ERR_PDF_TEMPLATE_NOT_FOUND_PREFIX + spec.getTemplateCode());
        }
        int totalCount = 0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        try (ByteArrayOutputStream out = new ByteArrayOutputStream(256 * 1024)) {
            Rectangle pageSize = FileWriterUtilHelper.mapPageSize(cfg.getPaperSize() != null ? cfg.getPaperSize() : ReportsConstants.DEFAULT_PAPER_SIZE_A4);
            if (ReportsConstants.DEFAULT_ORIENTATION_LANDSCAPE.equalsIgnoreCase(cfg.getOrientation())) {
                pageSize = pageSize.rotate();
            }
            Map<String, Integer> m = cfg.getMargins() != null ? cfg.getMargins() : Collections.emptyMap();
            Document doc = new Document(pageSize, m.getOrDefault(ReportsConstants.MARGIN_LEFT_KEY, 36), m.getOrDefault(ReportsConstants.MARGIN_RIGHT_KEY, 36), m.getOrDefault(ReportsConstants.MARGIN_TOP_KEY, 70), m.getOrDefault(ReportsConstants.MARGIN_BOTTOM_KEY, 50));
            PdfWriter writer = PdfWriter.getInstance(doc, out);
            FileWriterUtilHelper helper = new FileWriterUtilHelper();
            writer.setPageEvent(new PdfFooterBuilder(cfg, helper, s3Service, region, bucketName, accessKey, secretKey, bucketPath));
            doc.open();
            Font.FontFamily fam = FileWriterUtilHelper.mapFontFamily(Optional.ofNullable(cfg.getFontFamily()).orElse(ReportsConstants.DEFAULT_FONT_FAMILY_HELVETICA));
            if (fam == null) fam = Font.FontFamily.HELVETICA;
            Font titleFont = new Font(fam, Optional.ofNullable(cfg.getTitleFontSize()).orElse(14), Font.BOLD);
            Font headerFont = new Font(fam, Optional.ofNullable(cfg.getHeaderFontSize()).orElse(10), Font.BOLD);
            Font bodyFont = new Font(fam, Optional.ofNullable(cfg.getBodyFontSize()).orElse(9));
            if (cfg.isShowSummary() && spec != null) {
                PdfPTable summary = buildSummaryHeader(spec, headerFont, bodyFont);
                doc.add(summary);
                doc.add(Chunk.NEWLINE);
            }
            ReportTypeEnum type = (spec != null ? spec.getReportType() : null);
            if (type == null) {
                new PdfBodyBuilder(helper).buildBody(doc, cfg);
            } else {
                switch (type) {
                    case GENERAL:
                        PdfBodyBuilder.buildDataTable(doc, docs, spec, aesKey, cfg);
                        break;
                    default:
                        new PdfBodyBuilder(helper).buildBody(doc, cfg);
                }
            }
            doc.close();
            return out.toByteArray();
        } catch (Exception e) {
            throw new PdfRenderingException(ReportsConstants.ERR_PDF_GENERATION, e);
        }
    }

    public void writePdf(TemplateConfig cfg,
                     Iterator<Map<String, Object>> docs,
                     OutputStream outputStream,
                     ReportSpec spec,
                     String aesKey) {
    String templateName = (spec != null) ? spec.getTemplateCode() : cfg.getTemplateCode();
    log.info(ReportsConstants.LOG_PDF_GENERATION_START, templateName);
    if (cfg == null) {
        cfg = templateConfigRepository.findByTemplateCode(spec.getTemplateCode()).orElse(null);
    }
    if (cfg == null) {
        throw new IllegalStateException(
                ReportsConstants.ERR_PDF_TEMPLATE_NOT_FOUND_PREFIX + templateName);
    }
    Document doc = null;
    PdfWriter writer = null;
    try {
        Rectangle pageSize = FileWriterUtilHelper.mapPageSize(
                Optional.ofNullable(cfg.getPaperSize())
                        .orElse(ReportsConstants.DEFAULT_PAPER_SIZE_A4));
        if (ReportsConstants.DEFAULT_ORIENTATION_LANDSCAPE
                .equalsIgnoreCase(cfg.getOrientation())) {
            pageSize = pageSize.rotate();
        }
        Map<String, Integer> m = cfg.getMargins() != null
                ? cfg.getMargins()
                : Collections.emptyMap();
        doc = new Document(
                pageSize,
                m.getOrDefault(ReportsConstants.MARGIN_LEFT_KEY, 36),
                m.getOrDefault(ReportsConstants.MARGIN_RIGHT_KEY, 36),
                m.getOrDefault(ReportsConstants.MARGIN_TOP_KEY, 70),
                m.getOrDefault(ReportsConstants.MARGIN_BOTTOM_KEY, 50)
        );
        writer = PdfWriter.getInstance(doc, outputStream);
        FileWriterUtilHelper helper = new FileWriterUtilHelper();
        writer.setPageEvent(new PdfFooterBuilder(
                cfg, helper,
                s3Service, region,
                bucketName, accessKey,
                secretKey, bucketPath
        ));
        doc.open();
        Font.FontFamily fam = FileWriterUtilHelper.mapFontFamily(
                Optional.ofNullable(cfg.getFontFamily())
                        .orElse(ReportsConstants.DEFAULT_FONT_FAMILY_HELVETICA)
        );
        if (fam == null) {
            fam = Font.FontFamily.HELVETICA;
        }
        Font headerFont = new Font(
                fam,
                Optional.ofNullable(cfg.getHeaderFontSize()).orElse(10),
                Font.BOLD
        );
        Font bodyFont = new Font(
                fam,
                Optional.ofNullable(cfg.getBodyFontSize()).orElse(9)
        );
        if (cfg.isShowSummary() && spec != null) {
            PdfPTable summary = buildSummaryHeader(spec, headerFont, bodyFont);
            doc.add(summary);
            doc.add(Chunk.NEWLINE);
        }
        ReportTypeEnum type = (spec != null ? spec.getReportType() : null);
        if (type == null) {
            new PdfBodyBuilder(helper).buildBody(doc, cfg);
        } else {
            switch (type) {
                case GENERAL:
                    PdfBodyBuilder.buildDataTable(doc, docs, spec, aesKey, cfg);
                    break;
                default:
                    new PdfBodyBuilder(helper).buildBody(doc, cfg);
            }
        }
        log.info(ReportsConstants.LOG_PDF_GENERATION_DONE, templateName);
    } catch (Exception e) {
        throw new PdfRenderingException(ReportsConstants.ERR_PDF_GENERATION, e);
    } finally {
        if (doc != null && doc.isOpen()) {
            doc.close();
        }
        if (writer != null) {
            writer.close();
        }
        try {
            outputStream.flush();
        } catch (Exception ignored) {
        }
    }
}

    public static PdfPTable buildSummaryHeader(ReportSpec spec, Font headerFont, Font bodyFont) {
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);
        FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_NAME, FileWriterUtilHelper.nonNull(spec.getOutputFileName()), headerFont, bodyFont);
        FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FREQUENCY, spec.getReportFrequency() != null ? spec.getReportFrequency().name() : ReportsConstants.EMPTY_STRING, headerFont, bodyFont);
        LocalDate today = LocalDate.now();
        String todayStr = today.format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY));
        String yesterdayStr = today.minusDays(1).format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY));
        FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_CREATION_DATE, todayStr, headerFont, bodyFont);
        // --- Daily ---
        if (spec.hasExecutionDateRange()) {
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_FORDATE, spec.getExecutionFromDate().toString(), headerFont, bodyFont);
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_TODATE, spec.getExecutionToDate().toString(), headerFont, bodyFont);
        } else if (ReportFrequencyEnum.DAILY.equals(spec.getReportFrequency())) {
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_DATE, yesterdayStr, headerFont, bodyFont);
        }
        // --- Weekly ---
        else if (ReportFrequencyEnum.WEEKLY.equals(spec.getReportFrequency())) {
            LocalDate previousWeekDate = today.minusWeeks(1);
            LocalDate fromDate = previousWeekDate.with(DayOfWeek.MONDAY);
            LocalDate toDate = previousWeekDate.with(DayOfWeek.SUNDAY);
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_WEEK, fromDate.format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY)) + ReportsConstants.SPACE_DASH_SPACE + toDate.format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_FORMAT_DD_MM_YYYY)), headerFont, bodyFont);
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_FORDATE, fromDate.toString(), headerFont, bodyFont);
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_TODATE, toDate.toString(), headerFont, bodyFont);
        }
        // --- Monthly ---
        else if (ReportFrequencyEnum.MONTHLY.equals(spec.getReportFrequency())) {
            YearMonth previousMonth = YearMonth.now().minusMonths(1);
            String label = previousMonth.getMonth().getDisplayName(TextStyle.FULL, Locale.ENGLISH) + ReportsConstants.SPACE + previousMonth.getYear();
            LocalDate fromDate = previousMonth.atDay(1);
            LocalDate toDate = previousMonth.atEndOfMonth();
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_MONTH, label, headerFont, bodyFont);
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_FORDATE, fromDate.toString(), headerFont, bodyFont);
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_FOR_TODATE, toDate.toString(), headerFont, bodyFont);
        }
        return table;
    }

    public static PdfPTable buildSummaryFooter(ReportSpec spec, long totalCount, BigDecimal totalAmount, Font headerFont, Font bodyFont) {
        PdfPTable table = new PdfPTable(2);
        table.setWidthPercentage(100);
        if (spec.getReportType() == ReportTypeEnum.GENERAL) {
            FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_TOTAL_COUNT, String.valueOf(totalCount), headerFont, bodyFont);
            if (spec.getAmountFieldName() != null) {
                FileWriterUtilHelper.addSummaryRow(table, ReportsConstants.REPORT_LABEL_TOTAL_AMOUNT, totalAmount.toPlainString(), headerFont, bodyFont);
            }
        }
        return table;
    }
}
