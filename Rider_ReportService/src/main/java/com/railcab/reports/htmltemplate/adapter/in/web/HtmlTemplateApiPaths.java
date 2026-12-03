package com.railcab.reports.htmltemplate.adapter.in.web;

import com.railcab.reports.constants.ReportsConstants;

/**
 * Paths of the HTML-template endpoints. Each has its own entry in {@code privilege.json} (gateway and UAM copies);
 * reading a template stays on the existing {@code /template-config/inq} and {@code /getAll} privileges.
 */
public final class HtmlTemplateApiPaths {

    /** {@code /api/v1/reports/template-config/html} */
    public static final String BASE = ReportsConstants.API_TEMPLATECONFIG + "/html";
    public static final String CREATE = "/create";
    public static final String UPDATE = "/update";
    public static final String DELETE = "/delete";
    public static final String PREVIEW = "/preview";
    public static final String STARTER = "/starter";

    public static final String TAG = "Report templates (HTML)";

    public static final String MSG_CREATED = "HTML template created successfully";
    public static final String MSG_UPDATED = "HTML template updated successfully";
    public static final String MSG_DELETED = "HTML template deleted successfully";
    public static final String MSG_PREVIEWED = "HTML template preview rendered";
    public static final String MSG_GUIDE = "HTML template guide";

    private HtmlTemplateApiPaths() {
    }
}
