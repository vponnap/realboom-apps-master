package com.railcab.reports.generation.reportformats.xlsx.style;

import org.apache.poi.ss.usermodel.BorderStyle;
import org.apache.poi.ss.usermodel.CreationHelper;
import org.apache.poi.ss.usermodel.FillPatternType;
import org.apache.poi.ss.usermodel.HorizontalAlignment;
import org.apache.poi.xssf.streaming.SXSSFWorkbook;
import org.apache.poi.xssf.usermodel.XSSFCellStyle;
import org.apache.poi.xssf.usermodel.XSSFColor;
import org.apache.poi.xssf.usermodel.XSSFFont;
import org.springframework.stereotype.Component;

import com.railcab.reports.constants.ReportsConstants;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;

import lombok.extern.slf4j.Slf4j;

/**
 * XlsxStyleBuilder is responsible for constructing all Excel cell styles used
 * during XLSX report generation. It creates a reusable {@link XlsxStyleBundle}
 * consisting of:
 *
 * <ul>
 * <li><b>Header Style</b> – font, background color, border rules</li>
 * <li><b>Body Style</b> – font, wrapping, borders</li>
 * <li><b>Money Style</b> – numeric pattern (#,##0.00)</li>
 * <li><b>Date Style</b> – yyyy-MM-dd</li>
 * <li><b>DateTime Style</b> – yyyy-MM-dd HH:mm:ss</li>
 * </ul>
 *
 * <p>
 * The style configuration is driven entirely by {@link TemplateConfig},
 * enabling administrators to control:
 *
 * <ul>
 * <li>Font size & family (header/body)</li>
 * <li>Bold header text</li>
 * <li>Border visibility</li>
 * <li>Header background color (hex format)</li>
 * <li>Text wrapping rules</li>
 * </ul>
 *
 * <h3>Design Principles</h3>
 * <ul>
 * <li>Styles are created once and reused across all cells in a workbook</li>
 * <li>Compatible with Apache POI SXSSF streaming workbooks for large data
 * exports</li>
 * <li>Ensures visual consistency across all report variants (General, Summary,
 * Detailed Summary)</li>
 * </ul>
 */
@Component
@Slf4j
public class XlsxStyleBuilder {

    public static XlsxStyleBundle buildStyles(SXSSFWorkbook wb, TemplateConfig cfg) {

        CreationHelper ch = wb.getCreationHelper();

        // HEADER STYLE
        XSSFCellStyle header = (XSSFCellStyle) wb.createCellStyle();
        XSSFFont hFont = (XSSFFont) wb.createFont();
        hFont.setBold(Boolean.TRUE.equals(cfg.isHeaderBold()));
        hFont.setFontHeightInPoints(cfg.getXlsHeaderFontSize() != null ? cfg.getXlsHeaderFontSize().shortValue() : ReportsConstants.DEFAULT_HEADER_FONT_SIZE);

        if (cfg.getXlsHeaderFontFamily() != null) hFont.setFontName(cfg.getXlsHeaderFontFamily());

        header.setFont(hFont);

        // Header BG color
        if (cfg.getXlsheaderBgColor() != null && !cfg.getXlsheaderBgColor().trim().isEmpty()) {
            try {
                XSSFColor color = new XSSFColor(java.awt.Color.decode(cfg.getXlsheaderBgColor().trim()), null);
                header.setFillForegroundColor(color);
                header.setFillPattern(FillPatternType.SOLID_FOREGROUND);
            } catch (NumberFormatException ex) {
                log.warn(ReportsConstants.LOG_INVALID_HEADER_BG_COLOR, cfg.getXlsheaderBgColor());
            }
        }

        // Borders
        if (Boolean.TRUE.equals(cfg.isCellBorder())) {
            header.setBorderBottom(BorderStyle.THIN);
            header.setBorderTop(BorderStyle.THIN);
            header.setBorderRight(BorderStyle.THIN);
            header.setBorderLeft(BorderStyle.THIN);
        }

        // BODY STYLE
        XSSFCellStyle body = (XSSFCellStyle) wb.createCellStyle();
        XSSFFont bFont = (XSSFFont) wb.createFont();
        bFont.setFontHeightInPoints(cfg.getXlsBodyFontSize() != null ? cfg.getXlsBodyFontSize().shortValue() : ReportsConstants.DEFAULT_BODY_FONT_SIZE);

        if (cfg.getXlsBodyFontFamily() != null) bFont.setFontName(cfg.getXlsBodyFontFamily());

        body.setFont(bFont);
        body.setWrapText(Boolean.TRUE.equals(cfg.isWrapText()));

        if (Boolean.TRUE.equals(cfg.isCellBorder())) {
            body.setBorderBottom(BorderStyle.THIN);
            body.setBorderTop(BorderStyle.THIN);
            body.setBorderRight(BorderStyle.THIN);
            body.setBorderLeft(BorderStyle.THIN);
        }

        // Date formats
        XSSFCellStyle dateStyle = (XSSFCellStyle) wb.createCellStyle();
        dateStyle.setDataFormat(ch.createDataFormat().getFormat(ReportsConstants.DATE_FORMAT_YYYY_MM_DD_LOWER));

        XSSFCellStyle dateTimeStyle = (XSSFCellStyle) wb.createCellStyle();
        dateTimeStyle.setDataFormat(ch.createDataFormat().getFormat(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS_LOWER));

        XSSFCellStyle moneyStyle = (XSSFCellStyle) wb.createCellStyle();
        moneyStyle.setDataFormat(ch.createDataFormat().getFormat(ReportsConstants.MONEY_FORMAT));

        // AMOUNT HEADER STYLE
        XSSFCellStyle amountHeader = (XSSFCellStyle) wb.createCellStyle();
        amountHeader.cloneStyleFrom(header);
        amountHeader.setDataFormat(ch.createDataFormat().getFormat(ReportsConstants.MONEY_FORMAT));
        amountHeader.setAlignment(HorizontalAlignment.RIGHT);

        return new XlsxStyleBundle(header, body, moneyStyle, dateStyle, dateTimeStyle, amountHeader);
    }
}
