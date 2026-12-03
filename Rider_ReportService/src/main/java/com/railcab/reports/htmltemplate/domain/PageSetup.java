package com.railcab.reports.htmltemplate.domain;

import java.util.Locale;

/**
 * Default page size and orientation for an HTML template (the template's own CSS {@code @page} rule wins).
 *
 * @param paperSize   one of {@link HtmlTemplateConstants#PAPER_SIZES}
 * @param orientation PORTRAIT or LANDSCAPE
 */
public record PageSetup(String paperSize, String orientation) {

    /** A4 portrait. */
    public static final PageSetup DEFAULT = new PageSetup(HtmlTemplateConstants.DEFAULT_PAPER_SIZE,
            HtmlTemplateConstants.ORIENTATION_PORTRAIT);

    /**
     * Normalises optional values: blank means A4 / PORTRAIT, case is ignored. Unknown values are kept as given so that
     * {@link #validate()} can report them.
     */
    public static PageSetup of(String paperSize, String orientation) {
        String size = paperSize == null || paperSize.isBlank() ? HtmlTemplateConstants.DEFAULT_PAPER_SIZE
                : paperSize.trim().toUpperCase(Locale.ROOT);
        String turn = orientation == null || orientation.isBlank() ? HtmlTemplateConstants.ORIENTATION_PORTRAIT
                : orientation.trim().toUpperCase(Locale.ROOT);
        return new PageSetup(size, turn);
    }

    /** @return a field error for an unsupported size or orientation, or {@code null} when both are supported */
    public HtmlTemplateFieldError validate() {
        if (!HtmlTemplateConstants.PAPER_SIZES.contains(paperSize)) {
            return new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_PAPER_SIZE,
                    String.format(HtmlTemplateConstants.MSG_PAPER_SIZE, HtmlTemplateConstants.PAPER_SIZES));
        }
        if (!HtmlTemplateConstants.ORIENTATIONS.contains(orientation)) {
            return new HtmlTemplateFieldError(HtmlTemplateConstants.FIELD_ORIENTATION,
                    HtmlTemplateConstants.MSG_ORIENTATION);
        }
        return null;
    }

    /** @return the CSS {@code size} value, e.g. {@code A4 landscape} */
    public String cssSize() {
        return paperSize + " " + orientation.toLowerCase(Locale.ROOT);
    }
}
