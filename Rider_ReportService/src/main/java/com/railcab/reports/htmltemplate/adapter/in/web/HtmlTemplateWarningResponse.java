package com.railcab.reports.htmltemplate.adapter.in.web;

import com.railcab.reports.htmltemplate.domain.HtmlTemplateWarning;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * One finding as returned by the API.
 *
 * @param code    stable code (REMOVED_ELEMENT, UNKNOWN_PLACEHOLDER, ...) for the editor to translate
 * @param removal whether the sanitiser removed something (such a template is refused on save)
 * @param message English explanation
 * @param detail  the element, attribute, placeholder or shortened URL concerned
 */
@Schema(description = "A finding about an HTML template.")
public record HtmlTemplateWarningResponse(String code, boolean removal, String message, String detail) {

    /** Maps a domain finding. */
    public static HtmlTemplateWarningResponse of(HtmlTemplateWarning warning) {
        return new HtmlTemplateWarningResponse(warning.code().name(), warning.isRemoval(), warning.message(),
                warning.detail());
    }
}
