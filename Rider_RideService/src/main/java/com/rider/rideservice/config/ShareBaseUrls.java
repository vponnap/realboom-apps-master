package com.rider.rideservice.config;

import java.net.URI;
import java.net.URISyntaxException;
import java.util.Locale;

/** Parses and normalises the deployment's tracking-page origin ({@link ShareLinkProperties#defaultBaseUrl()}). */
public final class ShareBaseUrls {

    private ShareBaseUrls() {
    }

    /**
     * The value as {@code https://host[:port]}, or {@code null} when blank.
     *
     * @throws IllegalArgumentException when the value is not an absolute https origin (other scheme, no host, user info,
     *                                  a path other than "/", a query or a fragment)
     */
    public static String normaliseOrigin(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String trimmed = value.trim();
        URI uri;
        try {
            uri = new URI(trimmed);
        } catch (URISyntaxException e) {
            throw invalid(trimmed, "it is not a valid URL");
        }
        if (uri.getScheme() == null || !RideSettingKeys.SHARE_BASE_URL_SCHEME.equalsIgnoreCase(uri.getScheme())) {
            throw invalid(trimmed, "it must start with https://");
        }
        if (uri.getHost() == null || uri.getRawUserInfo() != null) {
            throw invalid(trimmed, "it must name a host and nothing else");
        }
        String path = uri.getRawPath();
        if (path != null && !path.isEmpty() && !path.matches("/+")) {
            throw invalid(trimmed, "it must have no path (the link adds /track itself)");
        }
        if (uri.getRawQuery() != null || uri.getRawFragment() != null) {
            throw invalid(trimmed, "it must have no query or fragment");
        }
        String origin = RideSettingKeys.SHARE_BASE_URL_SCHEME + "://" + uri.getHost().toLowerCase(Locale.ROOT);
        return uri.getPort() < 0 ? origin : origin + ":" + uri.getPort();
    }

    private static IllegalArgumentException invalid(String value, String reason) {
        return new IllegalArgumentException(RideSettingKeys.SHARE_DEFAULT_BASE_URL_PROPERTY + " '" + value
                + "' is not usable: " + reason + ".");
    }
}
