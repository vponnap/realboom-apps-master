package com.rider.rideservice.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Deployment-level live-trip sharing settings ({@code rider.share.*}).
 * <p>
 * {@code default-base-url} (env {@code RIDE_SHARE_BASE_URL}) is the tracking-page origin used when the admin setting
 * {@code ride.share.baseUrl} is blank (or live config is off), so sharing works without manual configuration; an admin
 * value always wins. It must be an absolute {@code https} origin with no path, query or fragment; a trailing slash is
 * dropped and scheme and host are lower-cased. An invalid value stops the service at startup (the binding fails), so a
 * mistyped deployment value is caught at deploy time rather than producing broken links. Blank means no fallback:
 * sharing then stays off until an admin fills the setting.
 *
 * @param defaultBaseUrl the normalised fallback origin, or {@code null} when none is configured
 */
@ConfigurationProperties(prefix = RideSettingKeys.SHARE_PROPERTIES_PREFIX)
public record ShareLinkProperties(String defaultBaseUrl) {

    public ShareLinkProperties {
        defaultBaseUrl = ShareBaseUrls.normaliseOrigin(defaultBaseUrl);
    }
}
