package com.rider.rideservice.config;

/**
 * The live-trip sharing rules of one ride's city and organization (see {@link RideSettings#shareLinks}).
 *
 * @param baseUrl            address of the public tracking page ({@code ride.share.baseUrl}); blank means sharing is off
 *                           unless {@link #withFallbackBaseUrl(String)} supplies the deployment default
 * @param maxHours           hard cap on a link's life from its creation ({@code ride.share.maxHours})
 * @param endedGraceMinutes  how long a link keeps answering "ENDED" after the ride stopped
 *                           ({@code ride.share.endedGraceMinutes})
 */
public record ShareLinkSettings(String baseUrl, int maxHours, int endedGraceMinutes) {

    /** The catalogue defaults, used when live config is off: sharing is off until a base address is configured. */
    public static ShareLinkSettings defaults() {
        return new ShareLinkSettings(RideSettingKeys.SHARE_BASE_URL_DEFAULT, RideSettingKeys.SHARE_MAX_HOURS_DEFAULT,
                RideSettingKeys.SHARE_ENDED_GRACE_MINUTES_DEFAULT);
    }

    /**
     * These settings with {@code fallback} (the deployment's {@code rider.share.default-base-url}) as the base address
     * when none is configured; unchanged when an address is configured (an admin value wins) or the fallback is blank.
     */
    public ShareLinkSettings withFallbackBaseUrl(String fallback) {
        if (enabled() || fallback == null || fallback.isBlank()) {
            return this;
        }
        return new ShareLinkSettings(fallback, maxHours, endedGraceMinutes);
    }

    /** True when a tracking-page address is configured. */
    public boolean enabled() {
        return baseUrl != null && !baseUrl.isBlank();
    }
}
