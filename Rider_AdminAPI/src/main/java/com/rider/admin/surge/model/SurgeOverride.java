package com.rider.admin.surge.model;

import lombok.Data;

import java.time.Instant;

/**
 * A zone's manual surge as the admin console sees it. Stored by Rider_PricingService on its geo zone (the zone id is
 * the Pricing geo-zone id), so {@code id} equals {@code zoneId}; the response shape of {@code /admin/surge/zones} is
 * unchanged ({@code zoneName} and {@code cityCode} are new, additive fields). The old {@code surge_overrides} document
 * table is no longer written.
 */
@Data
public class SurgeOverride {

    private String id;

    private String zoneId;
    private double multiplier;
    private Instant expiresAt;
    private boolean active = true;

    private String setBy;

    /** Not tracked by Pricing; always null. */
    private Instant createdAt;

    /** Pricing zone name. */
    private String zoneName;
    /** Pricing zone city. */
    private String cityCode;
}
