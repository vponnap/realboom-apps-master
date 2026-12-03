package com.railcab.reports.htmltemplate.domain;

import java.util.List;

/**
 * Font families every HTML-template PDF has, in fallback order (bundled Noto Sans fonts, SIL Open Font License 1.1).
 * Templates name them in CSS {@code font-family}; text in a script the named family lacks falls back to the others.
 */
public final class BundledFontFamilies {

    public static final String LATIN = "Noto Sans";
    public static final String DEVANAGARI = "Noto Sans Devanagari";
    public static final String TELUGU = "Noto Sans Telugu";
    public static final String TAMIL = "Noto Sans Tamil";
    public static final String KANNADA = "Noto Sans Kannada";
    public static final String MALAYALAM = "Noto Sans Malayalam";
    public static final String ARABIC = "Noto Sans Arabic";

    /** All families in fallback order. */
    public static final List<String> FAMILIES = List.of(LATIN, DEVANAGARI, TELUGU, TAMIL, KANNADA, MALAYALAM, ARABIC);

    private BundledFontFamilies() {
    }

    /** @return the CSS {@code font-family} list of all families, e.g. {@code 'Noto Sans', 'Noto Sans Devanagari', ...} */
    public static String cssFamilyList() {
        StringBuilder css = new StringBuilder();
        for (String family : FAMILIES) {
            if (css.length() > 0) {
                css.append(", ");
            }
            css.append('\'').append(family).append('\'');
        }
        return css.toString();
    }
}
