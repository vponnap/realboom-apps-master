package com.railcab.reports.htmltemplate.domain;

import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * The data model an HTML template can use: every placeholder name, where it is available and what it holds. This class
 * is the single source of truth for the model builder, the placeholder check and the reference the API returns
 * ({@code GET .../template-config/html/starter}); {@code docs/architecture/html-report-templates.md} mirrors it.
 */
public final class HtmlTemplateVariables {

    /* ---------------- report level ---------------- */
    public static final String REPORT_NAME = "reportName";
    public static final String REPORT_CODE = "reportCode";
    public static final String APPLICATION_NAME = "applicationName";
    public static final String PRODUCT_NAME = "productName";
    public static final String TEMPLATE_NAME = "templateName";
    public static final String GENERATED_AT = "generatedAt";
    public static final String GENERATED_DATE = "generatedDate";
    public static final String TIME_ZONE = "timeZone";
    public static final String FREQUENCY = "frequency";
    public static final String FROM_DATE = "fromDate";
    public static final String TO_DATE = "toDate";
    public static final String PARAMETERS = "parameters";
    public static final String HAS_PARAMETERS = "hasParameters";
    public static final String COLUMNS = "columns";
    public static final String COLUMN_COUNT = "columnCount";
    public static final String ROWS = "rows";
    public static final String ROW_COUNT = "rowCount";
    public static final String HAS_ROWS = "hasRows";
    public static final String TOTAL_COUNT = "totalCount";
    public static final String TOTAL_AMOUNT = "totalAmount";
    public static final String HAS_TOTAL_AMOUNT = "hasTotalAmount";
    public static final String CUSTOM_FIELDS = "customFields";
    public static final String HAS_CUSTOM_FIELDS = "hasCustomFields";

    /* ---------------- inside {{#rows}} ---------------- */
    public static final String ROW_NUMBER = "number";
    public static final String ROW_ODD = "odd";
    public static final String ROW_EVEN = "even";
    public static final String ROW_CELLS = "cells";
    public static final String ROW_FIELDS = "fields";

    /* ---------------- inside {{#columns}} / {{#parameters}} / {{#customFields}} ---------------- */
    public static final String COLUMN_KEY = "key";
    public static final String COLUMN_LABEL = "label";
    public static final String COLUMN_NUMBER = "number";
    public static final String PARAMETER_NAME = "name";
    public static final String PARAMETER_OPERATOR = "operator";
    public static final String PARAMETER_VALUE = "value";
    public static final String CUSTOM_FIELD_NAME = "name";
    public static final String CUSTOM_FIELD_LABEL = "label";
    public static final String CUSTOM_FIELD_DATA_TYPE = "dataType";

    /** Names Mustache itself understands inside any section: the current item and the loop helpers of JMustache. */
    public static final Set<String> BUILT_IN_NAMES = Set.of(".", "this", "-first", "-last", "-index");

    /** One documented placeholder. */
    public record Variable(String name, String availableIn, String type, String description) {
    }

    /** Everything a template can use, for the editor and the docs. */
    public static final List<Variable> REFERENCE = List.of(
            new Variable(REPORT_NAME, "report", "text", "Report name (the configuration's output file name, else its code)."),
            new Variable(REPORT_CODE, "report", "text", "Report code."),
            new Variable(APPLICATION_NAME, "report", "text", "Application (product) the template belongs to."),
            new Variable(PRODUCT_NAME, "report", "text", "Same as applicationName."),
            new Variable(TEMPLATE_NAME, "report", "text", "Name of this template."),
            new Variable(GENERATED_AT, "report", "text", "Generation date and time, dd-MM-yyyy HH:mm, in timeZone."),
            new Variable(GENERATED_DATE, "report", "text", "Generation date, dd-MM-yyyy, in timeZone."),
            new Variable(TIME_ZONE, "report", "text", "Time zone used for generatedAt (template, then report business zone, then service default)."),
            new Variable(FREQUENCY, "report", "text", "Report frequency (DAILY, WEEKLY, MONTHLY, ...), empty when not set."),
            new Variable(FROM_DATE, "report", "text", "Start of the report period, dd-MM-yyyy, empty when the run has no period."),
            new Variable(TO_DATE, "report", "text", "End of the report period, dd-MM-yyyy, empty when the run has no period."),
            new Variable(PARAMETERS, "report", "list", "Filters the report ran with; each item has name, operator, value."),
            new Variable(HAS_PARAMETERS, "report", "flag", "True when there is at least one parameter."),
            new Variable(COLUMNS, "report", "list", "Report columns in order; each item has key, label, number (1-based)."),
            new Variable(COLUMN_COUNT, "report", "number", "Number of columns."),
            new Variable(ROWS, "report", "list", "Data rows in order; each item has number, odd, even, cells, fields."),
            new Variable(ROW_COUNT, "report", "number", "Number of rows in this PDF."),
            new Variable(HAS_ROWS, "report", "flag", "True when there is at least one row."),
            new Variable(TOTAL_COUNT, "report", "number", "Total number of records (same as rowCount)."),
            new Variable(TOTAL_AMOUNT, "report", "text", "Sum of the report's amount column, plain decimal; empty when the report has no amount column."),
            new Variable(HAS_TOTAL_AMOUNT, "report", "flag", "True when the report has an amount column."),
            new Variable(CUSTOM_FIELDS, "report", "list", "The application's custom fields; each item has name, label, dataType. Their values are in each row's fields."),
            new Variable(HAS_CUSTOM_FIELDS, "report", "flag", "True when the application has custom fields."),
            new Variable(ROW_NUMBER, "rows", "number", "Row number, starting at 1."),
            new Variable(ROW_ODD, "rows", "flag", "True on rows 1, 3, 5, ..."),
            new Variable(ROW_EVEN, "rows", "flag", "True on rows 2, 4, 6, ... (use for striping)."),
            new Variable(ROW_CELLS, "rows", "list", "The row's values in column order, as text; print each with {{.}}."),
            new Variable(ROW_FIELDS, "rows", "map", "The row's values by column key or custom field name, e.g. {{fields.amount}}."),
            new Variable(".", "cells", "text", "The current cell's value."),
            new Variable(COLUMN_KEY, "columns", "text", "Column key (data field name)."),
            new Variable(COLUMN_LABEL, "columns", "text", "Column heading."),
            new Variable(COLUMN_NUMBER, "columns", "number", "Column number, starting at 1."),
            new Variable(PARAMETER_NAME, "parameters", "text", "Filtered field."),
            new Variable(PARAMETER_OPERATOR, "parameters", "text", "Filter operator."),
            new Variable(PARAMETER_VALUE, "parameters", "text", "Filter value."),
            new Variable(CUSTOM_FIELD_NAME, "customFields", "text", "Custom field name (key in a row's fields)."),
            new Variable(CUSTOM_FIELD_LABEL, "customFields", "text", "Custom field heading."),
            new Variable(CUSTOM_FIELD_DATA_TYPE, "customFields", "text", "Custom field data type."));

    private static final PlaceholderScope CELL_SCOPE = new PlaceholderScope(Set.of(), Map.of(), Set.of(), true);

    private static final PlaceholderScope ROW_SCOPE = new PlaceholderScope(
            Set.of(ROW_NUMBER, ROW_ODD, ROW_EVEN, ROW_CELLS, ROW_FIELDS),
            Map.of(ROW_CELLS, CELL_SCOPE), Set.of(ROW_FIELDS), false);

    private static final PlaceholderScope COLUMN_SCOPE = new PlaceholderScope(
            Set.of(COLUMN_KEY, COLUMN_LABEL, COLUMN_NUMBER), Map.of(), Set.of(), false);

    private static final PlaceholderScope PARAMETER_SCOPE = new PlaceholderScope(
            Set.of(PARAMETER_NAME, PARAMETER_OPERATOR, PARAMETER_VALUE), Map.of(), Set.of(), false);

    private static final PlaceholderScope CUSTOM_FIELD_SCOPE = new PlaceholderScope(
            Set.of(CUSTOM_FIELD_NAME, CUSTOM_FIELD_LABEL, CUSTOM_FIELD_DATA_TYPE), Map.of(), Set.of(), false);

    /** The top level of the data model. */
    public static final PlaceholderScope ROOT_SCOPE = new PlaceholderScope(
            Set.of(REPORT_NAME, REPORT_CODE, APPLICATION_NAME, PRODUCT_NAME, TEMPLATE_NAME, GENERATED_AT,
                    GENERATED_DATE, TIME_ZONE, FREQUENCY, FROM_DATE, TO_DATE, PARAMETERS, HAS_PARAMETERS, COLUMNS,
                    COLUMN_COUNT, ROWS, ROW_COUNT, HAS_ROWS, TOTAL_COUNT, TOTAL_AMOUNT, HAS_TOTAL_AMOUNT,
                    CUSTOM_FIELDS, HAS_CUSTOM_FIELDS),
            Map.of(ROWS, ROW_SCOPE, COLUMNS, COLUMN_SCOPE, PARAMETERS, PARAMETER_SCOPE, CUSTOM_FIELDS,
                    CUSTOM_FIELD_SCOPE),
            Set.of(), false);

    private HtmlTemplateVariables() {
    }
}
