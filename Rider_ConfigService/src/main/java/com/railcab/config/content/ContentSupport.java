package com.railcab.config.content;

import java.time.Instant;
import java.time.format.DateTimeParseException;
import java.util.regex.Pattern;

import com.railcab.config.common.ConfigException;
import com.railcab.config.setting.SettingConstants;

/** Normalisation and validation shared by the banner, FAQ and app-version services. */
public final class ContentSupport {

    private static final Pattern AUDIENCE = Pattern.compile("^[A-Z][A-Z_]{1,19}$");
    private static final Pattern LANGUAGE = Pattern.compile("^[a-z]{2,3}(-[A-Za-z]{2,4})?$");
    private static final Pattern APP = Pattern.compile("^[A-Z][A-Z0-9_]{1,29}$");
    private static final Pattern VERSION = Pattern.compile("^[0-9]+(\\.[0-9]+){0,3}([-+][0-9A-Za-z.-]+)?$");

    private ContentSupport() {
    }

    /** Upper-case audience, ALL when blank. */
    public static String audience(String raw) {
        if (raw == null || raw.isBlank()) {
            return ContentConstants.AUDIENCE_ALL;
        }
        String v = raw.trim().toUpperCase();
        if (!AUDIENCE.matcher(v).matches()) {
            throw new ConfigException("audience must be upper-case letters such as ALL, CUSTOMER or DRIVER");
        }
        return v;
    }

    /** Upper-case city code, or null when blank (meaning every city). */
    public static String city(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String v = raw.trim().toUpperCase();
        if (!SettingConstants.CITY_CODE.matcher(v).matches()) {
            throw new ConfigException("cityCode must be 2 to 20 letters, digits, - or _");
        }
        return v;
    }

    /** Lower-case language tag, or null when blank. */
    public static String language(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String v = raw.trim();
        if (!LANGUAGE.matcher(v).matches()) {
            throw new ConfigException("language must be a tag such as en, hi or en-IN");
        }
        return v.toLowerCase();
    }

    /** Upper-case app code such as CUSTOMER or DRIVER. */
    public static String app(String raw) {
        String v = raw == null ? "" : raw.trim().toUpperCase();
        if (!APP.matcher(v).matches()) {
            throw new ConfigException("app must be an upper-case code such as CUSTOMER or DRIVER");
        }
        return v;
    }

    /** ANDROID or IOS. */
    public static String platform(String raw) {
        String v = raw == null ? "" : raw.trim().toUpperCase();
        if (!v.equals(ContentConstants.PLATFORM_ANDROID) && !v.equals(ContentConstants.PLATFORM_IOS)) {
            throw new ConfigException("platform must be ANDROID or IOS");
        }
        return v;
    }

    /** A dotted numeric version such as 2.4.1. */
    public static String version(String raw, String field) {
        String v = raw == null ? "" : raw.trim();
        if (!VERSION.matcher(v).matches()) {
            throw new ConfigException(field + " must be a dotted version such as 2.4.1");
        }
        return v;
    }

    /** Optional ISO-8601 instant. */
    public static Instant instant(String raw, String field) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Instant.parse(raw.trim());
        } catch (DateTimeParseException e) {
            throw new ConfigException(field + " must be an ISO-8601 instant such as 2026-11-01T00:00:00Z");
        }
    }

    /** An absolute http(s) URL or an app-relative path starting with a slash. */
    public static String url(String raw, String field, boolean required) {
        if (raw == null || raw.isBlank()) {
            if (required) {
                throw new ConfigException(field + " is required");
            }
            return null;
        }
        String v = raw.trim();
        String lower = v.toLowerCase();
        if (!(lower.startsWith("https://") || lower.startsWith("http://") || v.startsWith("/"))) {
            throw new ConfigException(field + " must be an http(s) URL or a path starting with /");
        }
        return v;
    }

    /** Compares dotted versions numerically segment by segment (missing segments count as 0); suffixes are ignored. */
    public static int compareVersions(String a, String b) {
        int[] x = numbers(a);
        int[] y = numbers(b);
        for (int i = 0; i < Math.max(x.length, y.length); i++) {
            int p = i < x.length ? x[i] : 0;
            int q = i < y.length ? y[i] : 0;
            if (p != q) {
                return Integer.compare(p, q);
            }
        }
        return 0;
    }

    private static int[] numbers(String version) {
        String core = version.split("[-+]", 2)[0];
        String[] parts = core.split("\\.");
        int[] out = new int[parts.length];
        for (int i = 0; i < parts.length; i++) {
            try {
                out[i] = Integer.parseInt(parts[i].trim());
            } catch (NumberFormatException e) {
                out[i] = 0;
            }
        }
        return out;
    }
}
