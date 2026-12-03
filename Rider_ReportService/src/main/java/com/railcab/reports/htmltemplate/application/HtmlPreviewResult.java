package com.railcab.reports.htmltemplate.application;

import java.util.List;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;

/**
 * Result of a preview.
 *
 * @param pdf       the rendered PDF
 * @param pageCount pages in the PDF
 * @param warnings  everything found: removed constructs, unknown placeholders, parser repairs
 * @param saveable  whether the template would be accepted by create/update as it is (nothing had to be removed)
 */
public record HtmlPreviewResult(byte[] pdf, int pageCount, List<HtmlTemplateWarning> warnings, boolean saveable) {
}
