package com.railcab.reports.htmltemplate.domain;

/**
 * Port: makes HTML safe to render. Removes everything that can run code or reach outside the document (scripts,
 * frames, embedded objects, form controls, event handlers, external or file URLs, CSS imports and external
 * {@code url(...)}), keeps the layout markup, inline CSS and size-capped {@code data:} images.
 */
public interface HtmlSanitiser {

    /**
     * @param html any HTML (a document or a fragment)
     * @return the sanitised document and what was removed
     */
    SanitisedHtml sanitise(String html);
}
