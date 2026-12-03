package com.railcab.reports.htmltemplate.domain;

/**
 * Kinds of findings about an HTML template. The codes are part of the API (the editor shows a translated text per
 * code), so they are never renamed.
 */
public enum HtmlTemplateWarningCode {
    /** A forbidden element (script, iframe, object, form control, ...) was removed with its content. */
    REMOVED_ELEMENT(true),
    /** An element outside the allowed set was replaced by its content. */
    UNWRAPPED_ELEMENT(true),
    /** An event-handler or otherwise forbidden attribute was removed. */
    REMOVED_ATTRIBUTE(true),
    /** A link or resource reference (http, https, file, ftp, javascript, relative path, ...) was removed. */
    REMOVED_URL(true),
    /** A data: image was larger than allowed or not an allowed image type and was removed. */
    REMOVED_DATA_URI(true),
    /** A CSS {@code @import} rule was removed. */
    REMOVED_CSS_IMPORT(true),
    /** A CSS {@code @font-face} rule was removed (the service provides the fonts). */
    REMOVED_FONT_FACE(true),
    /** A CSS {@code url(...)} that is not an allowed data: image was replaced by {@code none}. */
    REMOVED_CSS_URL(true),
    /** A CSS construct that can run code or bind behaviour (expression(), behavior, -moz-binding) was removed. */
    REMOVED_CSS_EXPRESSION(true),
    /** A style sheet or style attribute hid a forbidden construct behind CSS escapes and was removed entirely. */
    REMOVED_OBFUSCATED_CSS(true),
    /** The HTML parser had to repair the markup (unclosed or misplaced tags); informational. */
    HTML_PARSE_ISSUE(false),
    /** A placeholder that is not part of the data model; it renders empty. */
    UNKNOWN_PLACEHOLDER(false),
    /** {@code {{fields.x}}} names a field that is not a column or custom field of the data; it renders empty. */
    UNKNOWN_FIELD(false),
    /** A triple-brace or {@code &} placeholder outputs a value without HTML escaping (the result is still sanitised). */
    UNESCAPED_PLACEHOLDER(false);

    private final boolean removal;

    HtmlTemplateWarningCode(boolean removal) {
        this.removal = removal;
    }

    /**
     * @return whether the finding means the sanitiser removed something (a template with such a finding is refused on
     *         save; preview still renders the sanitised result)
     */
    public boolean isRemoval() {
        return removal;
    }
}
