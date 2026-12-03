package com.rider.rideservice.time;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.Optional;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * The day a ride's sale counts on, for choosing the commission plan in force (docs/TIMEZONE_CONTRACT.md): the moment the ride was
 * booked, as a date in the organization's time zone, the same zone Rider_FranchiseService dates a new franchise's plans in, so a
 * plan opened "today" covers the organization's whole day. Ride timestamps are zone-less wall-clock values in the legacy zone, so
 * they are first turned into a moment in that zone. When the organization's zone is not known (no organization, an older UAM, UAM
 * down) the wall-clock day is used as before: by default both zones are Asia/Kolkata.
 */
@Component
public class SaleDayResolver {

    private final OrganizationZones zones;
    private final ZoneId legacyZone;
    private final Clock clock;

    @Autowired
    public SaleDayResolver(ObjectProvider<OrganizationZones> zones, RideTimeProperties time, Clock clock) {
        this(zones.getIfAvailable(), time.zone(), clock);
    }

    SaleDayResolver(OrganizationZones zones, ZoneId legacyZone, Clock clock) {
        this.zones = zones;
        this.legacyZone = legacyZone;
        this.clock = clock;
    }

    /** A resolver that knows no organization zone: the wall-clock day of the ride, as before (tests of other features). */
    public static SaleDayResolver wallClock(Clock clock) {
        return new SaleDayResolver(null, clock.getZone(), clock);
    }

    /** A resolver with the given organization zones, rides written in {@code legacyZone}. */
    public static SaleDayResolver of(OrganizationZones zones, ZoneId legacyZone, Clock clock) {
        return new SaleDayResolver(zones, legacyZone, clock);
    }

    /**
     * @param tenantId  the ride's organization (null or blank: no zone, the wall-clock day)
     * @param createdAt when the ride was booked, wall-clock in the legacy zone; null means now
     */
    public LocalDate saleDay(String tenantId, LocalDateTime createdAt) {
        Optional<ZoneId> zone = zones == null || tenantId == null || tenantId.isBlank() ? Optional.empty() : zones.zoneOf(tenantId);
        if (zone.isEmpty()) {
            return createdAt == null ? LocalDate.now(clock) : createdAt.toLocalDate();
        }
        Instant moment = createdAt == null ? clock.instant() : createdAt.atZone(legacyZone).toInstant();
        return LocalDate.ofInstant(moment, zone.get());
    }
}
