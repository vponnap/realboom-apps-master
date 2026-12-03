package com.railcab.reports.htmltemplate.domain;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Which {@code data:} URIs a template may use: base64 PNG, JPEG or GIF images up to a size limit. SVG is not allowed
 * (it can carry scripts and external references). Pure; shared by the sanitiser and the renderer's resource guard.
 */
public final class DataUriPolicy {

    private static final Pattern IMAGE_DATA_URI =
            Pattern.compile("^data:image/(png|jpeg|jpg|gif);base64,([A-Za-z0-9+/=\\s]+)$", Pattern.CASE_INSENSITIVE);
    private static final String DATA_SCHEME = "data:";

    /** How a URI was judged. */
    public enum Verdict {
        /** An allowed image within the size limit. */
        ALLOWED,
        /** An allowed image type but larger than the limit. */
        TOO_LARGE,
        /** A data: URI that is not an allowed image (SVG, HTML, text, malformed). */
        NOT_ALLOWED_DATA,
        /** Not a data: URI at all (http, https, file, ftp, javascript, relative path, ...). */
        NOT_DATA
    }

    private final int maxBytes;

    /** @param maxBytes largest decoded image in bytes */
    public DataUriPolicy(int maxBytes) {
        this.maxBytes = maxBytes;
    }

    /**
     * @param uri a URI as written in the template (may be {@code null})
     * @return the verdict
     */
    public Verdict judge(String uri) {
        if (uri == null) {
            return Verdict.NOT_DATA;
        }
        String trimmed = uri.trim();
        if (!trimmed.toLowerCase(Locale.ROOT).startsWith(DATA_SCHEME)) {
            return Verdict.NOT_DATA;
        }
        Matcher matcher = IMAGE_DATA_URI.matcher(trimmed);
        if (!matcher.matches()) {
            return Verdict.NOT_ALLOWED_DATA;
        }
        String payload = matcher.group(2).replaceAll("\\s", "");
        long padding = payload.endsWith("==") ? 2 : payload.endsWith("=") ? 1 : 0;
        long decoded = payload.length() / 4L * 3L - padding;
        return decoded <= maxBytes ? Verdict.ALLOWED : Verdict.TOO_LARGE;
    }

    /** @return whether {@code uri} is an allowed image within the size limit */
    public boolean isAllowed(String uri) {
        return judge(uri) == Verdict.ALLOWED;
    }
}
