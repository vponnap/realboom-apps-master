package com.railcab.reports.htmltemplate.domain;

import java.util.List;

/** Fixed values of the HTML template feature (field names, page sizes, messages). */
public final class HtmlTemplateConstants {

    /* ---------------- request / template field names used in field errors ---------------- */
    public static final String FIELD_HTML_BODY = "htmlBody";
    public static final String FIELD_REPORT_FORMAT = "reportFormat";
    public static final String FIELD_PAPER_SIZE = "paperSize";
    public static final String FIELD_ORIENTATION = "orientation";
    public static final String FIELD_TEMPLATE_KIND = "templateKind";
    public static final String FIELD_HTML_TEMPLATE_CODE = "htmlTemplateCode";
    public static final String FIELD_TEMPLATE_CODE = "templateCode";
    public static final String FIELD_SAMPLE_ROWS = "sampleData.rows";

    /* ---------------- page setup ---------------- */
    public static final String DEFAULT_PAPER_SIZE = "A4";
    public static final String ORIENTATION_PORTRAIT = "PORTRAIT";
    public static final String ORIENTATION_LANDSCAPE = "LANDSCAPE";
    /** Paper sizes an HTML template may use (CSS {@code @page size} keywords). */
    public static final List<String> PAPER_SIZES = List.of("A3", "A4", "A5", "LETTER", "LEGAL");
    public static final List<String> ORIENTATIONS = List.of(ORIENTATION_PORTRAIT, ORIENTATION_LANDSCAPE);

    /* ---------------- formatting ---------------- */
    public static final String GENERATED_AT_PATTERN = "dd-MM-yyyy HH:mm";
    public static final String DATE_PATTERN = "dd-MM-yyyy";
    /** Separator ReportRowFlattener uses for nested keys, same as the code-built PDF. */
    public static final String FLATTEN_SEPARATOR = "_";
    public static final String PREVIEW_FILE_NAME = "html-template-preview.pdf";
    public static final String PDF_CONTENT_TYPE = "application/pdf";
    public static final String HASH_ALGORITHM = "SHA-256";
    /** Longest detail (URL, element text) echoed back in a finding. */
    public static final int MAX_DETAIL_LENGTH = 80;
    /** Most findings of one kind reported for one template (the rest are counted only). */
    public static final int MAX_FINDINGS = 200;

    /* ---------------- messages (English; the API also returns a stable code per finding) ---------------- */
    public static final String MSG_BODY_REQUIRED = "The HTML template body is required.";
    public static final String MSG_BODY_TOO_LARGE = "The HTML template is %d bytes; the limit is %d bytes.";
    public static final String MSG_PDF_ONLY = "An HTML template applies to PDF output only; reportFormat must be PDF.";
    public static final String MSG_PAPER_SIZE = "paperSize must be one of %s.";
    public static final String MSG_ORIENTATION = "orientation must be PORTRAIT or LANDSCAPE.";
    public static final String MSG_FORBIDDEN_CONSTRUCTS =
            "The template contains %d construct(s) that are not allowed and would be removed; see details.removed.";
    public static final String MSG_SYNTAX = "Placeholder syntax error: %s";
    public static final String MSG_SET_DELIMITER = "Changing the placeholder delimiters ({{=...=}}) is not supported.";
    public static final String MSG_PARTIAL = "Partials and template inheritance ({{>...}}, {{<...}}, {{$...}}) are not supported.";
    public static final String MSG_UNCLOSED_SECTION = "Section {{#%s}} is never closed.";
    public static final String MSG_UNEXPECTED_CLOSE = "{{/%s}} closes a section that is not open (open: %s).";
    public static final String MSG_UNTERMINATED_TAG = "A placeholder starting with {{ is not closed with }}.";
    public static final String MSG_ROW_LIMIT =
            "This report has more than %d rows; an HTML template renders at most %d rows per PDF. Narrow the filters or use Excel output.";
    public static final String MSG_PREVIEW_ROW_LIMIT = "Sample data may contain at most %d rows.";
    public static final String MSG_PAGE_LIMIT = "The PDF would have %d pages; the limit is %d pages.";
    public static final String MSG_RENDER_TIMEOUT = "Rendering the PDF took longer than %d seconds and was stopped.";
    public static final String MSG_RENDER_BUSY = "PDF rendering is busy; try again shortly.";
    public static final String MSG_RENDER_FAILED = "The HTML template could not be rendered to PDF.";
    public static final String MSG_KIND_MISMATCH_CREATE =
            "HTML templates are created with POST /api/v1/reports/template-config/html/create.";
    public static final String MSG_KIND_MISMATCH_UPDATE =
            "This is an HTML template; change it with POST /api/v1/reports/template-config/html/update.";
    public static final String MSG_KIND_MISMATCH_DELETE =
            "This is an HTML template; delete it with POST /api/v1/reports/template-config/html/delete.";
    public static final String MSG_KIND_MISMATCH_PREVIEW =
            "HTML templates are previewed with POST /api/v1/reports/template-config/html/preview.";
    public static final String MSG_KIND_MISMATCH_ROLLBACK = "HTML templates cannot be rolled back through this endpoint.";
    public static final String MSG_KIND_CHANGE = "A template's kind cannot be changed.";
    public static final String MSG_NOT_HTML = "Template %s is not an HTML template.";
    public static final String MSG_HTML_TEMPLATE_NOT_FOUND = "HTML template %s was not found.";
    public static final String MSG_HTML_TEMPLATE_CODE_IN_STYLE_SLOT =
            "templateCode %s is an HTML template; select HTML templates with htmlTemplateCode (PDF output only).";
    public static final String MSG_HTML_TEMPLATE_NEEDS_PDF =
            "htmlTemplateCode is set but the report has no PDF output; an HTML template applies to PDF output only.";
    public static final String MSG_VALIDATION_SUMMARY = "The HTML template is not valid.";

    private HtmlTemplateConstants() {
    }
}
