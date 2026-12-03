package com.railcab.franchise.domain;

import java.time.DateTimeException;
import java.time.ZoneId;
import java.util.Optional;

/** Reads an organization's IANA time-zone name safely. Pure, no state. */
public final class OrganizationZones {

    private OrganizationZones() {
    }

    /** The zone named, or empty when the name is blank or not a zone the runtime knows. */
    public static Optional<ZoneId> parse(String name) {
        if (name == null || name.isBlank()) {
            return Optional.empty();
        }
        try {
            return Optional.of(ZoneId.of(name.trim()));
        } catch (DateTimeException e) {
            return Optional.empty();
        }
    }
}
