package com.rider.pricingservice.dto;

import com.rider.pricingservice.domain.GeoZoneEntity;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A zone's manual surge, as the internal zone-surge endpoints return it.
 *
 * @param zoneId     Pricing geo-zone id
 * @param zoneName   zone name
 * @param cityCode   zone's city (may be null)
 * @param multiplier surge multiplier; null when cleared
 * @param expiresAt  expiry (UTC); null = until cleared
 * @param setBy      admin that set it
 * @param active     true when set and not expired
 */
public record ZoneSurgeOverrideResponse(String zoneId, String zoneName, String cityCode, BigDecimal multiplier,
                                        Instant expiresAt, String setBy, boolean active) {

    /** The zone's surge as seen at {@code now}. */
    public static ZoneSurgeOverrideResponse from(GeoZoneEntity zone, Instant now) {
        return new ZoneSurgeOverrideResponse(zone.getId(), zone.getName(), zone.getCity(), zone.getSurgeMultiplier(),
                zone.getSurgeExpiresAt(), zone.getSurgeSetBy(), zone.hasActiveSurge(now));
    }
}
