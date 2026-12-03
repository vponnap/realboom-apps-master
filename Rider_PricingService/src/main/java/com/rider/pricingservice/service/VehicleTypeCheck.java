package com.rider.pricingservice.service;

import com.railcab.configclient.vehicle.VehicleTypeCatalogue;
import com.rider.pricingservice.security.TenantAccess;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Component;

/**
 * Tells whether a vehicle-type code is one the Config catalogue knows, for the admin writes that store a code (a rate
 * card line, a geo-zone filter). The catalogue is owned by Rider_ConfigService, so a typo is caught there rather than
 * saved as a rate nothing will ever use.
 *
 * <p>This never blocks pricing: only the two admin writes ask, fare estimates do not. It fails open: when live config
 * is off (no catalogue bean), when Config cannot be reached and no recent copy exists, or when Config answers with no
 * types at all (a catalogue that was never set up), every code is accepted and a warning is logged once per such spell.
 */
@Component
@Slf4j
public class VehicleTypeCheck {

    private final Supplier<VehicleTypeCatalogue> catalogue;
    private final AtomicBoolean warned = new AtomicBoolean(false);

    @Autowired
    public VehicleTypeCheck(ObjectProvider<VehicleTypeCatalogue> catalogue) {
        this(catalogue::getIfAvailable);
    }

    /** For tests and wiring without Spring: {@code supplier} returns the catalogue, or null when there is none. */
    public VehicleTypeCheck(Supplier<VehicleTypeCatalogue> catalogue) {
        this.catalogue = catalogue;
    }

    /** A check that accepts every code (no catalogue), for callers that do not validate against Config. */
    public static VehicleTypeCheck notChecked() {
        return new VehicleTypeCheck(() -> null);
    }

    /**
     * True only when the catalogue answers with a non-empty set and the code (already normalized) is not in it.
     * Uses the current caller's organization.
     */
    public boolean isUnknown(String code) {
        VehicleTypeCatalogue source = catalogue.get();
        if (source == null) {
            warnOnce("live config is off, so vehicle-type codes are not checked against the Config catalogue");
            return false;
        }
        Optional<Set<String>> codes = source.codes(TenantAccess.stamp());
        if (codes.isEmpty() || codes.get().isEmpty()) {
            warnOnce("the Config vehicle-type catalogue is not available (or empty), so vehicle-type codes are not checked");
            return false;
        }
        warned.set(false);
        return !codes.get().contains(code);
    }

    private void warnOnce(String message) {
        if (warned.compareAndSet(false, true)) {
            log.warn("Accepting vehicle-type codes unchecked: {}", message);
        }
    }
}
