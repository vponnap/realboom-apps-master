package com.railcab.reports.htmltemplate.domain;

/**
 * A render limit was reached (rows per PDF, pages per PDF, render time). Mapped to HTTP 422 for preview; during report
 * generation it fails the job with the same clear message.
 */
public class HtmlTemplateLimitException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Which limit was reached. */
    public enum Limit {
        ROWS, PAGES, RENDER_TIME
    }

    private final Limit limit;
    private final long allowed;

    public HtmlTemplateLimitException(Limit limit, long allowed, String message) {
        super(message);
        this.limit = limit;
        this.allowed = allowed;
    }

    public Limit getLimit() {
        return limit;
    }

    public long getAllowed() {
        return allowed;
    }
}
