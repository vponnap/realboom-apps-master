package com.railcab.reports.htmltemplate.domain;

/**
 * A template endpoint was called for the other kind of template (an HTML template on a STYLE endpoint, or the
 * reverse). Mapped to HTTP 400 with the message, which names the right endpoint. This keeps the HTML-template
 * privileges meaningful: HTML templates can only be changed through the HTML endpoints.
 */
public class TemplateKindMismatchException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    public TemplateKindMismatchException(String message) {
        super(message);
    }
}
