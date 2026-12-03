package com.rider.admin.integration.pricing;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.math.BigDecimal;
import java.time.Instant;

/**
 * A zone's manual surge as Rider_PricingService returns it ({@code ZoneSurgeOverrideResponse}).
 *
 * @param zoneId     Pricing geo-zone id
 * @param zoneName   zone name
 * @param cityCode   zone city
 * @param multiplier multiplier; null when cleared
 * @param expiresAt  expiry; null = until cleared
 * @param setBy      admin that set it
 * @param active     set and not expired
 */
@JsonIgnoreProperties(ignoreUnknown = true)
public record PricingZoneSurge(String zoneId, String zoneName, String cityCode, BigDecimal multiplier,
                               Instant expiresAt, String setBy, boolean active) {
}
