package com.railcab.reports.htmltemplate.domain;

/**
 * A validation message for one request field.
 *
 * @param field   the field ({@code htmlBody}, {@code reportFormat}, {@code paperSize}, ...)
 * @param message what is wrong, in English
 */
public record HtmlTemplateFieldError(String field, String message) {
}
