package com.railcab.reports.htmltemplate.domain;

/**
 * Rendering an HTML template to PDF failed for a reason other than a limit (engine error, missing template). The
 * message is safe to show; the cause is logged, never returned to the client.
 */
public class HtmlTemplateRenderException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final boolean busy;

    public HtmlTemplateRenderException(String message, Throwable cause) {
        this(message, cause, false);
    }

    /**
     * @param busy true when the render was refused because every render slot and queue place is taken (HTTP 503)
     */
    public HtmlTemplateRenderException(String message, Throwable cause, boolean busy) {
        super(message, cause);
        this.busy = busy;
    }

    /** @return whether the renderer was too busy to accept the work */
    public boolean isBusy() {
        return busy;
    }
}
