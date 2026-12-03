package com.railcab.reports.htmltemplate.domain;

/**
 * One finding about an HTML template: something the sanitiser removed, or a placeholder that will render empty.
 *
 * @param code    stable code (see {@link HtmlTemplateWarningCode})
 * @param message short English explanation for logs and API clients without a translation for the code
 * @param detail  what it was about: the element/attribute name, the placeholder, a shortened URL (never data values)
 */
public record HtmlTemplateWarning(HtmlTemplateWarningCode code, String message, String detail) {

    /** @return whether the sanitiser removed something */
    public boolean isRemoval() {
        return code != null && code.isRemoval();
    }

    /** @return a one-line form ("CODE: detail") as stored in the template's {@code htmlWarnings} */
    public String asLine() {
        return detail == null || detail.isEmpty() ? code.name() : code.name() + ": " + detail;
    }
}
