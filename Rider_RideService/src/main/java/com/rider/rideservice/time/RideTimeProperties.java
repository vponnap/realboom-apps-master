package com.rider.rideservice.time;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.DateTimeException;
import java.time.ZoneId;

/**
 * Time configuration of the ride service.
 *
 * @param legacyZone IANA zone in which zone-less ride timestamps (created/scheduled) are written and
 *                   in which zone-less client input is read. Defaults to Asia/Kolkata; an unknown id
 *                   stops the service at startup instead of silently shifting every comparison.
 */
@ConfigurationProperties(prefix = RideTimeConstants.PROPERTY_PREFIX)
public record RideTimeProperties(String legacyZone) {

    public RideTimeProperties {
        if (legacyZone == null || legacyZone.isBlank()) {
            legacyZone = RideTimeConstants.DEFAULT_LEGACY_ZONE;
        }
        legacyZone = legacyZone.trim();
        try {
            ZoneId.of(legacyZone);
        } catch (DateTimeException e) {
            throw new IllegalArgumentException(
                    "railcab.time.legacy-zone is not a valid IANA zone id: " + legacyZone, e);
        }
    }

    /** The default configuration (Asia/Kolkata). */
    public static RideTimeProperties defaults() {
        return new RideTimeProperties(null);
    }

    /** The parsed zone. */
    public ZoneId zone() {
        return ZoneId.of(legacyZone);
    }
}
