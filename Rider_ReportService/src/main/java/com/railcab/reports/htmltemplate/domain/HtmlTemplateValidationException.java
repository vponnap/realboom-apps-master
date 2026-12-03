package com.railcab.reports.htmltemplate.domain;

import java.util.List;

/**
 * An HTML template (or a selection of one) is not acceptable: too large, wrong output format, a placeholder syntax
 * error, or constructs the sanitiser would remove. Mapped to HTTP 400 with the field errors and the removed constructs.
 */
public class HtmlTemplateValidationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final transient List<HtmlTemplateFieldError> fieldErrors;
    private final transient List<HtmlTemplateWarning> removed;

    /**
     * @param fieldErrors one message per offending field (at least one)
     * @param removed     constructs the sanitiser removed, empty when the problem is not about forbidden content
     */
    public HtmlTemplateValidationException(List<HtmlTemplateFieldError> fieldErrors, List<HtmlTemplateWarning> removed) {
        super(fieldErrors == null || fieldErrors.isEmpty() ? HtmlTemplateConstants.MSG_VALIDATION_SUMMARY
                : fieldErrors.get(0).message());
        this.fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
        this.removed = removed == null ? List.of() : List.copyOf(removed);
    }

    /** Convenience for a single field error without removals. */
    public static HtmlTemplateValidationException of(String field, String message) {
        return new HtmlTemplateValidationException(List.of(new HtmlTemplateFieldError(field, message)), List.of());
    }

    public List<HtmlTemplateFieldError> getFieldErrors() {
        return fieldErrors;
    }

    public List<HtmlTemplateWarning> getRemoved() {
        return removed;
    }
}
