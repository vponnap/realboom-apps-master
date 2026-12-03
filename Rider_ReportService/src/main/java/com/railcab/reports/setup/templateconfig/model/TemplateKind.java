package com.railcab.reports.setup.templateconfig.model;

/**
 * What a report template is made of.
 *
 * <ul>
 * <li>{@link #STYLE}: the original kind. The template only selects styles (fonts, colours, header/footer, watermark)
 * for a PDF or Excel file that the service builds in code. Every template stored before the HTML kind existed is a
 * STYLE template (a missing value reads as STYLE; no stored data is rewritten).</li>
 * <li>{@link #HTML}: an administrator writes the whole page as HTML and CSS with logic-less placeholders; the service
 * fills it with the report's data and renders it to PDF. Applies to PDF output only.</li>
 * </ul>
 */
public enum TemplateKind {
    /** Style-only template for the code-built PDF / Excel layout (default for all existing templates). */
    STYLE,
    /** Administrator-written HTML + CSS template, rendered to PDF. */
    HTML
}
