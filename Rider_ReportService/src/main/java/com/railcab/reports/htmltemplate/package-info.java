/**
 * HTML report templates (template kind {@code HTML}): an administrator writes a page in HTML + CSS with logic-less
 * Mustache placeholders, the service fills it with a report's data, sanitises the result and renders it to PDF.
 *
 * <p>Layers (dependencies point inward):
 * <ul>
 * <li>{@code domain}: the template vocabulary, warnings, limits and exceptions, the placeholder scanner, and the ports
 * {@code HtmlSanitiser}, {@code TemplateFiller}, {@code HtmlPdfRenderer}, {@code CustomFieldCatalog},
 * {@code HtmlTemplateAuditTrail}. Plain Java.</li>
 * <li>{@code application}: {@code HtmlTemplateApplicationService} (check a template before it is saved, preview it,
 * render a report with it) and the data-model builder.</li>
 * <li>{@code adapter.in.web}: the {@code /api/v1/reports/template-config/html/**} endpoints.</li>
 * <li>{@code adapter.out}: jsoup sanitiser, JMustache filler, OpenHTMLtoPDF renderer, audit trail and custom-field
 * catalogue adapters.</li>
 * <li>{@code config}: properties ({@code railcab.reports.html-template.*}) and wiring.</li>
 * </ul>
 *
 * <p>The placeholder reference lives in {@link com.railcab.reports.htmltemplate.domain.HtmlTemplateVariables} and in
 * {@code docs/architecture/html-report-templates.md}.
 */
package com.railcab.reports.htmltemplate;
