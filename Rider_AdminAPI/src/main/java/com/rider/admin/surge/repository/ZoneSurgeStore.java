package com.rider.admin.surge.repository;

import com.rider.admin.surge.model.SurgeOverride;

import java.time.Instant;
import java.util.List;

/**
 * Port for the manual zone surges, which Rider_PricingService owns (on its geo zones) and applies to fares. A
 * downstream outage surfaces as a 503 {@code riderException}, never as an empty list.
 */
public interface ZoneSurgeStore {

    /** Zones of the caller's organization with a manual surge that has not expired. */
    List<SurgeOverride> findActive();

    /** Sets or replaces the zone's manual surge. */
    SurgeOverride set(String zoneId, double multiplier, Instant expiresAt, String setBy);

    /** Removes the zone's manual surge. */
    void clear(String zoneId);
}
