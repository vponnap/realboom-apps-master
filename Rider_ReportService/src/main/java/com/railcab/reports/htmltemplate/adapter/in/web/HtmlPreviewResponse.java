package com.railcab.reports.htmltemplate.adapter.in.web;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * {@code responseObject} of a successful preview.
 *
 * @param contentType always {@code application/pdf}
 * @param fileName    suggested file name
 * @param pdfBase64   the PDF, base64-encoded
 * @param sizeBytes   PDF size in bytes
 * @param pageCount   pages in the PDF
 * @param saveable    whether create/update would accept the template as it is (nothing had to be removed)
 * @param warnings    removed constructs, unknown placeholders, parser repairs
 */
@Schema(description = "Rendered preview of an HTML template.")
public record HtmlPreviewResponse(String contentType, String fileName, String pdfBase64, int sizeBytes, int pageCount,
        boolean saveable, List<HtmlTemplateWarningResponse> warnings) {
}
