package com.matrimonial.api.util;

/**
 * Buckets a User-Agent into a coarse device/browser pair - shared by UserSessionService
 * (recorded once at login) and JwtAuthenticationFilter (recomputed on every request to
 * catch a token used from a materially different device/browser than it was issued to,
 * see the class comment there). Deliberately coarse rather than the raw UA string: a
 * browser version bump between requests must NOT look like a different device.
 */
public final class UserAgentParser {

    private UserAgentParser() {
    }

    public static String parseDevice(String userAgent) {
        String ua = userAgent == null ? "" : userAgent.toLowerCase();
        if (ua.contains("windows")) return "Windows desktop";
        if (ua.contains("mac os") || ua.contains("macintosh")) return "macOS desktop";
        if (ua.contains("android")) return "Android device";
        if (ua.contains("iphone") || ua.contains("ipad")) return "iOS device";
        if (ua.contains("linux")) return "Linux desktop";
        return "Unknown device";
    }

    public static String parseBrowser(String userAgent) {
        String ua = userAgent == null ? "" : userAgent.toLowerCase();
        if (ua.contains("edg/")) return "Microsoft Edge";
        if (ua.contains("chrome/")) return "Google Chrome";
        if (ua.contains("firefox/")) return "Mozilla Firefox";
        if (ua.contains("safari/") && !ua.contains("chrome/")) return "Safari";
        return "Web browser";
    }
}
