package com.railcab.reports.htmltemplate.adapter.in.web;

import java.util.List;
import java.util.Map;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * Body ({@code requestObject}) of {@code POST /api/v1/reports/template-config/html/preview}.
 *
 * @param htmlBody     the template to render (not saved)
 * @param paperSize    A3, A4, A5, LETTER or LEGAL (default A4)
 * @param orientation  PORTRAIT or LANDSCAPE (default PORTRAIT)
 * @param productName  application whose name and custom fields are used (optional)
 * @param templateName template name for {{templateName}} (optional)
 * @param timeZone     IANA zone for {{generatedAt}} (optional)
 * @param sampleData   data to fill in; without columns the built-in sample rows are used
 */
@JsonIgnoreProperties(ignoreUnknown = true)
@Schema(description = "Preview an HTML template with sample data.")
public record HtmlPreviewRequest(
        @Schema(description = "HTML template body.", requiredMode = Schema.RequiredMode.REQUIRED) String htmlBody,
        @Schema(description = "Paper size: A3, A4, A5, LETTER, LEGAL.", example = "A4") String paperSize,
        @Schema(description = "PORTRAIT or LANDSCAPE.", example = "PORTRAIT") String orientation,
        @Schema(description = "Application whose name and custom fields fill the model.") String productName,
        @Schema(description = "Template name shown by {{templateName}}.") String templateName,
        @Schema(description = "IANA time zone for {{generatedAt}}.", example = "Asia/Kolkata") String timeZone,
        @Schema(description = "Sample data; omit (or send no columns) to use the built-in sample rows.") SampleData sampleData) {

    /** Sample data. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record SampleData(String reportName, String frequency, String fromDate, String toDate,
            List<Column> columns, List<Map<String, Object>> rows, List<Parameter> parameters,
            List<CustomField> customFields, String amountKey) {
    }

    /** A column. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Column(String key, String label) {
    }

    /** A filter shown in {{#parameters}}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record Parameter(String name, String operator, String value) {
    }

    /** A custom field shown in {{#customFields}}. */
    @JsonIgnoreProperties(ignoreUnknown = true)
    public record CustomField(String name, String label, String dataType) {
    }
}
