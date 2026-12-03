package com.railcab.reports.htmltemplate.application;

import java.util.List;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateVariables;

/**
 * What the template editor needs to help an author: a starter template to copy, the placeholder reference, the font
 * families, the page options and the limits.
 *
 * @param starterHtml     the built-in starter template
 * @param variables       every placeholder of the data model
 * @param fontFamilies    bundled font families, in fallback order
 * @param paperSizes      allowed paper sizes
 * @param orientations    allowed orientations
 * @param maxBodyBytes    largest template body
 * @param maxRows         most rows per PDF
 * @param maxPreviewRows  most sample rows per preview
 * @param maxPages        most pages per PDF
 * @param maxDataUriBytes largest embedded image
 */
public record HtmlTemplateGuide(String starterHtml, List<HtmlTemplateVariables.Variable> variables,
        List<String> fontFamilies, List<String> paperSizes, List<String> orientations, int maxBodyBytes, int maxRows,
        int maxPreviewRows, int maxPages, int maxDataUriBytes) {
}
