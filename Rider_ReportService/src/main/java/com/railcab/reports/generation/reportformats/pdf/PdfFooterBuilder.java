package com.railcab.reports.generation.reportformats.pdf;

import com.railcab.reports.constants.ReportsConstants;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Optional;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.web.multipart.MultipartFile;

import com.itextpdf.text.BaseColor;
import com.itextpdf.text.Document;
import com.itextpdf.text.Element;
import com.itextpdf.text.Font;
import com.itextpdf.text.Image;
import com.itextpdf.text.Phrase;
import com.itextpdf.text.Rectangle;
import com.itextpdf.text.pdf.ColumnText;
import com.itextpdf.text.pdf.PdfContentByte;
import com.itextpdf.text.pdf.PdfPageEvent;
import com.itextpdf.text.pdf.PdfPageEventHelper;
import com.itextpdf.text.pdf.PdfWriter;
import com.railcab.reports.generation.reportformats.pdf.exception.PdfRenderingException;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.generation.storage.s3.S3Service;
import com.railcab.reports.util.file.FileWriterUtilHelper;

/**
 * PDF page event handler responsible for rendering dynamic headers, footers,
 * and watermarks for all pages generated through iText.
 *
 * <p>
 * This class is used together with {@link PdfWriter#setPageEvent(PdfPageEvent)}
 * to automatically draw the following elements on every page:
 *
 * <ul>
 * <li><b>Header</b> (logo + header text)</li>
 * <li><b>Footer</b> (generated timestamp, page number, footer text)</li>
 * <li><b>Watermark</b> (diagonal translucent text)</li>
 * </ul>
 *
 * <p>
 * All styling—including font family, colors, size, alignment, watermark
 * opacity, logo image bytes, and visibility flags—is derived from
 * {@link TemplateConfig}.
 *
 * <p>
 * This component ensures that headers and footers remain consistent across all
 * report types (General / Summary / Detailed / Switch Summary) and supports
 * custom branding & regulatory compliance requirements.
 */
public class PdfFooterBuilder extends PdfPageEventHelper {

    private final TemplateConfig cfg;
    private final FileWriterUtilHelper helper;
    private final Font footerFont;
    private final S3Service s3Service;
    private final String region;
    private final String bucketName;
    private final String accessKey;
    private final String secretKey;
    private final String bucketPath;

    /**
     * Creates a PdfFooterBuilder instance using the provided template
     * configuration.
     *
     * @param cfg    configuration object containing font styles, header/footer
     *               text, watermark text, logo bytes, and visibility settings
     * @param helper utility helper for color mapping, font family resolution, and
     *               logo retrieval. If {@code null}, a default instance of
     *               {@link FileWriterUtilHelper} is created.
     */
    public PdfFooterBuilder(TemplateConfig cfg, FileWriterUtilHelper helper, S3Service s3Service, String region, String bucketName, String accessKey, String secretKey, String bucketPath) {
        this.cfg = cfg;
        this.helper = (helper != null) ? helper : new FileWriterUtilHelper();
        this.s3Service = s3Service;
        this.region = region;
        this.bucketName = bucketName;
        this.accessKey = accessKey;
        this.secretKey = secretKey;
        this.bucketPath = bucketPath;
        int safeBodyFontSize = 9;
        try {
            if (cfg != null && cfg.getBodyFontSize() != null) {
                safeBodyFontSize = cfg.getBodyFontSize();
            }
        } catch (Exception ignored) {
        }
        Font.FontFamily safeFamily = Font.FontFamily.HELVETICA; // fallback
        try {
            if (cfg != null && cfg.getFontFamily() != null) {
                Font.FontFamily mapped = FileWriterUtilHelper.mapFontFamily(cfg.getFontFamily());
                if (mapped != null) {
                    safeFamily = mapped;
                }
            }
        } catch (Exception ignored) {
        }
        this.footerFont = new Font(safeFamily, safeBodyFontSize, Font.NORMAL, BaseColor.DARK_GRAY);
    }

    /**
     * Called by iText at the start of each page.
     * <p>
     * Responsible for rendering:
     * <ul>
     * <li>Company or product <b>logo</b> (if configured)</li>
     * <li>Custom <b>header text</b> aligned to the top-right</li>
     * </ul>
     *
     * <p>
     * The header layout is computed using the document's margins and page size.
     *
     * @param writer   active {@link PdfWriter} instance
     * @param document the current PDF document
     * @throws PdfRenderingException if logo retrieval, image rendering, or font
     *                               conversion fails
     */
   @Override
	public void onStartPage(PdfWriter writer, Document document) {
		PdfContentByte cb = writer.getDirectContent();
		Rectangle pageSize = document.getPageSize();
		float xLeft = document.left();
		float xRight = document.right();
		float yTop = document.top() + 20;
		try {

			if (cfg.getLogoAsset() != null) {
				try {
					MultipartFile logoFile = s3Service.loadMultipartFileFromS3(bucketName,
							s3Service.extractObjectKeyFromS3Url(cfg.getLogoAsset().getFilePath()), region, accessKey,
							secretKey);
					if (logoFile != null && !logoFile.isEmpty()) {
						byte[] logoBytes = logoFile.getBytes();
						Image logo = Image.getInstance(logoBytes);
						logo.scaleAbsolute(60, 40);
						logo.setAbsolutePosition(xLeft, yTop);
						cb.addImage(logo);
					}
				} catch (Exception ex) {
					System.err.println("Logo loading failed. Continuing without logo.");
				}
			}
			if (cfg.getHeaderText() != null) {

				int titleFontSize = Optional.ofNullable(cfg.getTitleFontSize()).orElse(12);

				Font titleFont = new Font(FileWriterUtilHelper.mapFontFamily(cfg.getFontFamily()), titleFontSize,
						Font.BOLD);
				float yText = pageSize.getTop() - 25;

				ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT, new Phrase(cfg.getHeaderText(), titleFont), xRight,
						yText, 0);
			}
		} catch (Exception e) {
			System.err.println("Header rendering failed but PDF will continue.");
		}
	}

    /**
     * Called by iText at the end of each page.
     * <p>
     * Responsible for rendering:
     *
     * <ul>
     * <li><b>Watermark text</b> across the page diagonally (if enabled)</li>
     * <li><b>Generated timestamp</b> (left-aligned) — based on
     * {@link TemplateConfig#getShowGeneratedDate()}</li>
     * <li><b>Page number</b> (right-aligned) — based on
     * {@link TemplateConfig#getShowPageNumber()}</li>
     * <li><b>Footer text</b> (center-aligned)</li>
     * </ul>
     *
     * <p>
     * The font family and sizes used for footer elements are derived from
     * {@link TemplateConfig}.
     *
     * @param writer   active {@link PdfWriter} instance
     * @param document the current PDF document
     * @throws PdfRenderingException if watermark or footer rendering fails
     */
    @Override
	public void onEndPage(PdfWriter writer, Document document) {

		PdfContentByte cb = writer.getDirectContent();
		super.onEndPage(writer, document);
		try {
			if (cfg.getWatermarkText() != null) {

				Font wmFont = new Font(FileWriterUtilHelper.mapFontFamily(cfg.getFontFamily()),
						cfg.getWatermarkFontSize() != null ? cfg.getWatermarkFontSize() : 60, Font.BOLD,
						new BaseColor(200, 200, 200, 50));

				Phrase watermark = new Phrase(cfg.getWatermarkText(), wmFont);

				Rectangle page = document.getPageSize();
				float centerX = (page.getLeft() + page.getRight()) / 2;
				float centerY = (page.getTop() + page.getBottom()) / 2;

				ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, watermark, centerX, centerY, 45);
			}

		} catch (Exception e) {
			System.err.println("Watermark rendering failed but PDF will continue.");
		}

		float left = document.left();
		float right = document.right();
		float bottom = document.bottom() - 15f;
		float center = (left + right) / 2;
		if (Boolean.TRUE.equals(cfg.getShowGeneratedDate())) {
			String ts = LocalDateTime.now().format(DateTimeFormatter.ofPattern(ReportsConstants.DATE_TIME_FORMAT_YYYY_MM_DD_HH_MM_SS));
			ColumnText.showTextAligned(cb, Element.ALIGN_LEFT, new Phrase(ts, footerFont), left, bottom, 0);
		}
		if (Boolean.TRUE.equals(cfg.getShowPageNumber())) {
			ColumnText.showTextAligned(cb, Element.ALIGN_RIGHT,
					new Phrase("Page " + writer.getPageNumber(), footerFont), right, bottom, 0);
		}
		if (cfg.getFooterText() != null) {
			ColumnText.showTextAligned(cb, Element.ALIGN_CENTER, new Phrase(cfg.getFooterText(), footerFont), center,
					bottom, 0);
		}
	}
}
