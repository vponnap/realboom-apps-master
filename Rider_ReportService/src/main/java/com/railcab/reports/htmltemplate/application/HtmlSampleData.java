package com.railcab.reports.htmltemplate.application;

import java.util.List;
import java.util.Map;

/**
 * Data for a preview. Every part is optional; a preview without sample data uses
 * {@link HtmlTemplateSamples#BUILT_IN}.
 *
 * @param reportName   report name shown in the template
 * @param frequency    report frequency text
 * @param fromDate     period start text
 * @param toDate       period end text
 * @param columns      columns in order
 * @param rows         rows as maps from column key (or custom field name) to value
 * @param parameters   filters to show
 * @param customFields custom fields of the application
 * @param amountKey    column key whose values are summed into totalAmount (optional)
 */
public record HtmlSampleData(String reportName, String frequency, String fromDate, String toDate,
        List<Column> columns, List<Map<String, Object>> rows, List<Parameter> parameters,
        List<CustomFieldSample> customFields, String amountKey) {

    /** A column. */
    public record Column(String key, String label) {
    }

    /** A filter. */
    public record Parameter(String name, String operator, String value) {
    }

    /** A custom field. */
    public record CustomFieldSample(String name, String label, String dataType) {
    }
}
