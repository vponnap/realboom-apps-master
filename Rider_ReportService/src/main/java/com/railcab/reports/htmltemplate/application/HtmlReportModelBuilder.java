package com.railcab.reports.htmltemplate.application;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.DateTimeException;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import com.railcab.reports.htmltemplate.domain.CustomFieldCatalog;
import com.railcab.reports.htmltemplate.domain.CustomFieldCatalog.CustomField;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateConstants;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateLimitException;
import com.railcab.reports.htmltemplate.domain.HtmlTemplateVariables;
import com.railcab.reports.setup.reportsconfig.model.ReportSpec;
import com.railcab.reports.setup.reportsconfig.model.SearchFilterRequest;
import com.railcab.reports.setup.templateconfig.model.TemplateConfig;
import com.railcab.reports.util.file.FileWriterUtilHelper;
import com.railcab.reports.util.report.ReportRowFlattener;

/**
 * Builds the data model ({@link HtmlTemplateVariables}) a template is filled with, from a report run or from preview
 * sample data. Values are converted to text exactly as the code-built PDF does (same row flattening, same
 * {@code FileWriterUtilHelper.stringify}), so an HTML-template PDF shows the same values. The model holds only maps,
 * lists, strings, numbers and booleans.
 */
public class HtmlReportModelBuilder {

    private final Clock clock;
    private final CustomFieldCatalog customFieldCatalog;
    private final String defaultTimeZone;

    /**
     * @param clock              source of "now" (injected for deterministic tests)
     * @param customFieldCatalog the application's custom fields
     * @param defaultTimeZone    zone used when neither the template nor the report names a valid one
     */
    public HtmlReportModelBuilder(Clock clock, CustomFieldCatalog customFieldCatalog, String defaultTimeZone) {
        this.clock = clock;
        this.customFieldCatalog = customFieldCatalog;
        this.defaultTimeZone = defaultTimeZone;
    }

    /** Report-level values that are not columns or rows. */
    private record Header(String reportName, String reportCode, String applicationName, String templateName,
            String frequency, String fromDate, String toDate, List<Map<String, Object>> parameters, ZoneId zone) {
    }

    /**
     * Model for a report run.
     *
     * @param template the HTML template
     * @param spec     the report configuration being run
     * @param rows     the report's rows (read once)
     * @param maxRows  most rows allowed
     * @throws HtmlTemplateLimitException when the report has more rows than allowed
     */
    public Map<String, Object> forReport(TemplateConfig template, ReportSpec spec, Iterator<Map<String, Object>> rows,
            int maxRows) {
        DateTimeFormatter date = DateTimeFormatter.ofPattern(HtmlTemplateConstants.DATE_PATTERN);
        boolean hasPeriod = spec.hasExecutionDateRange();
        Header header = new Header(
                firstText(spec.getOutputFileName(), spec.getReportCode()),
                text(spec.getReportCode()),
                text(template.getProductName()),
                text(template.getTemplateName()),
                spec.getReportFrequency() == null ? "" : spec.getReportFrequency().name(),
                hasPeriod ? spec.getExecutionFromDate().format(date) : "",
                hasPeriod ? spec.getExecutionToDate().format(date) : "",
                parametersOf(spec.getFilters()),
                zone(template.getRenderTimeZone(), spec.getBusinessTimeZone(), spec.getScheduleTimeZone()));
        List<HtmlSampleData.Column> columns = columnsOf(spec);
        Set<String> sensitive = spec.getSensitiveColumns() == null ? Set.of() : new HashSet<>(spec.getSensitiveColumns());
        return assemble(header, columns, rows, spec.getAmountFieldName(),
                customFieldCatalog.fieldsOf(template.getProductName()), sensitive, maxRows);
    }

    /**
     * Model for a preview.
     *
     * @param sample       sample data ({@code null} = built-in sample)
     * @param productName  application (optional; its custom fields are used when the sample has none)
     * @param templateName template name (optional)
     * @param timeZone     zone (optional)
     * @param maxRows      most rows allowed
     */
    public Map<String, Object> forPreview(HtmlSampleData sample, String productName, String templateName,
            String timeZone, int maxRows) {
        HtmlSampleData data = sample == null ? HtmlTemplateSamples.BUILT_IN : sample;
        List<Map<String, Object>> parameters = new ArrayList<>();
        if (data.parameters() != null) {
            for (HtmlSampleData.Parameter parameter : data.parameters()) {
                if (parameter != null) {
                    parameters.add(parameter(parameter.name(), parameter.operator(), parameter.value()));
                }
            }
        }
        Header header = new Header(text(data.reportName()), "", text(productName), text(templateName),
                text(data.frequency()), text(data.fromDate()), text(data.toDate()), parameters, zone(timeZone));
        List<HtmlSampleData.Column> columns = data.columns() == null ? List.of() : data.columns();
        List<Map<String, Object>> rows = data.rows() == null ? List.of() : data.rows();
        return assemble(header, columns, rows.iterator(), data.amountKey(), customFieldsOf(data, productName),
                Set.of(), maxRows);
    }

    /** @return the keys a row's {@code fields} map will have for this sample (columns and custom fields) */
    public Set<String> fieldKeysOf(HtmlSampleData sample, String productName) {
        HtmlSampleData data = sample == null ? HtmlTemplateSamples.BUILT_IN : sample;
        Set<String> keys = new LinkedHashSet<>();
        if (data.columns() != null) {
            data.columns().stream().filter(c -> c != null && c.key() != null).forEach(c -> keys.add(c.key()));
        }
        customFieldsOf(data, productName).forEach(f -> keys.add(f.name()));
        return keys;
    }

    private List<CustomField> customFieldsOf(HtmlSampleData data, String productName) {
        if (data.customFields() != null && !data.customFields().isEmpty()) {
            List<CustomField> fields = new ArrayList<>();
            for (HtmlSampleData.CustomFieldSample field : data.customFields()) {
                if (field != null && field.name() != null) {
                    fields.add(new CustomField(field.name(), firstText(field.label(), field.name()),
                            text(field.dataType()), false));
                }
            }
            return fields;
        }
        return customFieldCatalog.fieldsOf(productName);
    }

    private Map<String, Object> assemble(Header header, List<HtmlSampleData.Column> columns,
            Iterator<Map<String, Object>> rows, String amountKey, List<CustomField> customFields,
            Set<String> sensitiveKeys, int maxRows) {
        Map<String, Object> model = new LinkedHashMap<>();
        ZonedDateTime now = ZonedDateTime.now(clock.withZone(header.zone()));
        model.put(HtmlTemplateVariables.REPORT_NAME, header.reportName());
        model.put(HtmlTemplateVariables.REPORT_CODE, header.reportCode());
        model.put(HtmlTemplateVariables.APPLICATION_NAME, header.applicationName());
        model.put(HtmlTemplateVariables.PRODUCT_NAME, header.applicationName());
        model.put(HtmlTemplateVariables.TEMPLATE_NAME, header.templateName());
        model.put(HtmlTemplateVariables.GENERATED_AT,
                now.format(DateTimeFormatter.ofPattern(HtmlTemplateConstants.GENERATED_AT_PATTERN)));
        model.put(HtmlTemplateVariables.GENERATED_DATE,
                now.format(DateTimeFormatter.ofPattern(HtmlTemplateConstants.DATE_PATTERN)));
        model.put(HtmlTemplateVariables.TIME_ZONE, header.zone().getId());
        model.put(HtmlTemplateVariables.FREQUENCY, header.frequency());
        model.put(HtmlTemplateVariables.FROM_DATE, header.fromDate());
        model.put(HtmlTemplateVariables.TO_DATE, header.toDate());
        model.put(HtmlTemplateVariables.PARAMETERS, header.parameters());
        model.put(HtmlTemplateVariables.HAS_PARAMETERS, !header.parameters().isEmpty());

        List<Map<String, Object>> columnModel = new ArrayList<>();
        List<String> keys = new ArrayList<>();
        for (HtmlSampleData.Column column : columns) {
            if (column == null || column.key() == null) {
                continue;
            }
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(HtmlTemplateVariables.COLUMN_KEY, column.key());
            item.put(HtmlTemplateVariables.COLUMN_LABEL, firstText(column.label(), column.key()));
            item.put(HtmlTemplateVariables.COLUMN_NUMBER, keys.size() + 1);
            columnModel.add(item);
            keys.add(column.key());
        }
        model.put(HtmlTemplateVariables.COLUMNS, columnModel);
        model.put(HtmlTemplateVariables.COLUMN_COUNT, columnModel.size());

        List<String> extraFieldKeys = new ArrayList<>();
        List<Map<String, Object>> customFieldModel = new ArrayList<>();
        for (CustomField field : customFields) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put(HtmlTemplateVariables.CUSTOM_FIELD_NAME, field.name());
            item.put(HtmlTemplateVariables.CUSTOM_FIELD_LABEL, field.label());
            item.put(HtmlTemplateVariables.CUSTOM_FIELD_DATA_TYPE, field.dataType());
            customFieldModel.add(item);
            if (!field.sensitive() && !sensitiveKeys.contains(field.name()) && !keys.contains(field.name())) {
                extraFieldKeys.add(field.name());
            }
        }
        model.put(HtmlTemplateVariables.CUSTOM_FIELDS, customFieldModel);
        model.put(HtmlTemplateVariables.HAS_CUSTOM_FIELDS, !customFieldModel.isEmpty());

        BigDecimal total = BigDecimal.ZERO;
        List<Map<String, Object>> rowModel = new ArrayList<>();
        Iterator<Map<String, Object>> source = rows == null ? Collections.emptyIterator() : rows;
        while (source.hasNext()) {
            Map<String, Object> raw = source.next();
            if (rowModel.size() >= maxRows) {
                throw new HtmlTemplateLimitException(HtmlTemplateLimitException.Limit.ROWS, maxRows,
                        String.format(HtmlTemplateConstants.MSG_ROW_LIMIT, maxRows, maxRows));
            }
            Map<String, Object> flat = raw == null ? Map.of()
                    : ReportRowFlattener.flattenRow(raw, HtmlTemplateConstants.FLATTEN_SEPARATOR);
            if (amountKey != null) {
                total = total.add(FileWriterUtilHelper.safeToBigDecimal(flat.get(amountKey)));
            }
            rowModel.add(row(rowModel.size() + 1, flat, keys, extraFieldKeys));
        }
        model.put(HtmlTemplateVariables.ROWS, rowModel);
        model.put(HtmlTemplateVariables.ROW_COUNT, rowModel.size());
        model.put(HtmlTemplateVariables.HAS_ROWS, !rowModel.isEmpty());
        model.put(HtmlTemplateVariables.TOTAL_COUNT, rowModel.size());
        model.put(HtmlTemplateVariables.TOTAL_AMOUNT, amountKey == null ? "" : total.toPlainString());
        model.put(HtmlTemplateVariables.HAS_TOTAL_AMOUNT, amountKey != null);
        return model;
    }

    private static Map<String, Object> row(int number, Map<String, Object> flat, List<String> keys,
            List<String> extraFieldKeys) {
        List<String> cells = new ArrayList<>(keys.size());
        Map<String, Object> fields = new LinkedHashMap<>();
        for (String key : keys) {
            String value = FileWriterUtilHelper.stringify(flat.get(key));
            cells.add(value);
            fields.put(key, value);
        }
        for (String key : extraFieldKeys) {
            if (flat.containsKey(key)) {
                fields.put(key, FileWriterUtilHelper.stringify(flat.get(key)));
            }
        }
        Map<String, Object> row = new LinkedHashMap<>();
        row.put(HtmlTemplateVariables.ROW_NUMBER, number);
        row.put(HtmlTemplateVariables.ROW_ODD, number % 2 == 1);
        row.put(HtmlTemplateVariables.ROW_EVEN, number % 2 == 0);
        row.put(HtmlTemplateVariables.ROW_CELLS, cells);
        row.put(HtmlTemplateVariables.ROW_FIELDS, fields);
        return row;
    }

    /** Columns as the code-built PDF resolves them: customized headings first, else the plain column list. */
    private static List<HtmlSampleData.Column> columnsOf(ReportSpec spec) {
        List<HtmlSampleData.Column> columns = new ArrayList<>();
        if (spec.getCustomizedHeaderColumns() != null && !spec.getCustomizedHeaderColumns().isEmpty()) {
            spec.getCustomizedHeaderColumns().forEach((key, label) -> columns.add(new HtmlSampleData.Column(key, label)));
        } else if (spec.getHeaderColumns() != null) {
            spec.getHeaderColumns().forEach(key -> columns.add(new HtmlSampleData.Column(key, key)));
        }
        return columns;
    }

    private static List<Map<String, Object>> parametersOf(List<SearchFilterRequest> filters) {
        List<Map<String, Object>> parameters = new ArrayList<>();
        if (filters == null) {
            return parameters;
        }
        for (SearchFilterRequest filter : filters) {
            if (filter != null && filter.getFieldName() != null) {
                parameters.add(parameter(filter.getFieldName(), filter.getOperator(), filter.getFieldValue()));
            }
        }
        return parameters;
    }

    private static Map<String, Object> parameter(String name, String operator, String value) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put(HtmlTemplateVariables.PARAMETER_NAME, text(name));
        item.put(HtmlTemplateVariables.PARAMETER_OPERATOR, text(operator));
        item.put(HtmlTemplateVariables.PARAMETER_VALUE, text(value));
        return item;
    }

    /** The first valid zone id among the candidates, else the service default (else UTC). */
    ZoneId zone(String... candidates) {
        for (String candidate : candidates) {
            if (candidate != null && !candidate.isBlank()) {
                try {
                    return ZoneId.of(candidate.trim());
                } catch (DateTimeException ignored) {
                    // not a valid zone id: try the next candidate
                }
            }
        }
        try {
            return ZoneId.of(defaultTimeZone);
        } catch (DateTimeException | NullPointerException ex) {
            return ZoneId.of("UTC");
        }
    }

    private static String text(String value) {
        return value == null ? "" : value;
    }

    private static String firstText(String first, String second) {
        return first != null && !first.isBlank() ? first : text(second);
    }
}
