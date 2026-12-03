package com.rider.rideservice.time;

import java.time.ZoneId;
import java.util.Optional;

/** The time zone an organization counts its days in (UAM owns it). Never throws: empty when it is not known right now. */
public interface OrganizationZones {

    Optional<ZoneId> zoneOf(String tenantId);
}
