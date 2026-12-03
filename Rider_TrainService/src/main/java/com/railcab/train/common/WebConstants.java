package com.railcab.train.common;

/** HTTP response values shared by the controllers that stream files (ticket PDFs). */
public final class WebConstants {

    private WebConstants() {
    }

    public static final String X_CONTENT_TYPE_OPTIONS = "X-Content-Type-Options";
    public static final String NOSNIFF = "nosniff";
    public static final String NO_CACHE = "no-cache";
    /** File name of an e-ticket (ERS) PDF is {@code ERS_<pnr>.pdf}. */
    public static final String ERS_FILE_PREFIX = "ERS_";
    public static final String PDF_EXTENSION = ".pdf";
}
