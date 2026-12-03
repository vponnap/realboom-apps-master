package com.railcab.config.qa.domain;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Checks of web addresses that come with an upload. Pure and stateless. */
public final class QaUrls {

    private QaUrls() {
    }

    /**
     * Whether the text is an absolute http or https address with a host (no spaces, no other scheme such as
     * {@code javascript:} or {@code file:}).
     *
     * @param text the address, may be null
     */
    public static boolean isHttpUrl(String text) {
        if (text == null || text.isBlank() || !text.equals(text.strip())) {
            return false;
        }
        try {
            URI uri = new URI(text);
            String scheme = uri.getScheme() == null ? "" : uri.getScheme().toLowerCase(Locale.ROOT);
            return ("http".equals(scheme) || "https".equals(scheme)) && uri.getHost() != null && !uri.getHost().isBlank();
        } catch (URISyntaxException e) {
            return false;
        }
    }
}
