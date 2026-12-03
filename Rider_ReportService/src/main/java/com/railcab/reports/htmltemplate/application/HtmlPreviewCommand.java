package com.railcab.reports.htmltemplate.application;

/**
 * A preview request.
 *
 * @param htmlBody     the template to preview (not saved)
 * @param paperSize    default paper size (optional, A4)
 * @param orientation  default orientation (optional, PORTRAIT)
 * @param productName  application whose name and custom fields fill the model (optional)
 * @param templateName template name shown in the model (optional)
 * @param timeZone     zone for generatedAt (optional; service default)
 * @param sampleData   data to fill in (optional; built-in sample rows)
 */
public record HtmlPreviewCommand(String htmlBody, String paperSize, String orientation, String productName,
        String templateName, String timeZone, HtmlSampleData sampleData) {
}
