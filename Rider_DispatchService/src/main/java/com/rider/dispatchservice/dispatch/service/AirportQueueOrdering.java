package com.rider.dispatchservice.dispatch.service;

import com.rider.dispatchservice.dispatch.dto.NearbyDriverCandidate;
import com.rider.dispatchservice.driver.model.DriverEntity;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;

/**
 * Airport queue ({@code dispatch.airportQueue.enabled}): when the pickup is inside a queue-enabled zone, candidates
 * waiting inside that same zone come first, the one available the longest first; everyone else follows in the normal
 * ranking. Off, no zone, or Pricing unavailable: the ranking is returned unchanged.
 * <p>
 * "Available since" is the driver's {@code updated_at} ({@link DriverEntity#getUpdatedAt()}): every status change
 * (coming online, going back to AVAILABLE after a trip, a decline or an expired offer) writes it, so for an AVAILABLE
 * driver it is when they last became available. A profile edit also writes it, which moves that driver to the back
 * of the queue; there is no separate "available since" column. A driver with no time is placed last of the queue.
 */
@Component
@RequiredArgsConstructor
public class AirportQueueOrdering {

    private final DispatchSettings dispatchSettings;
    private final QueueZoneDirectory queueZoneDirectory;

    /**
     * @param ranked    candidates in ranking order
     * @param drivers   the candidates' driver records by id (for "available since")
     * @param pickupLat pickup latitude
     * @param pickupLng pickup longitude
     * @param cityCode  the ride's city, null for none
     * @param tenantId  the ride's organization
     * @return the candidates, queue first when the queue applies
     */
    public List<NearbyDriverCandidate> order(List<NearbyDriverCandidate> ranked, Map<String, DriverEntity> drivers,
                                             double pickupLat, double pickupLng, String cityCode, String tenantId) {
        if (ranked.isEmpty() || !dispatchSettings.airportQueueEnabled(cityCode, tenantId)) {
            return ranked;
        }
        Optional<QueueZone> zone = queueZoneDirectory.queueZones(cityCode, tenantId)
                .flatMap(zones -> zones.stream().filter(z -> z.contains(pickupLat, pickupLng)).findFirst());
        if (zone.isEmpty()) {
            return ranked;
        }
        List<NearbyDriverCandidate> queued = new ArrayList<>();
        List<NearbyDriverCandidate> others = new ArrayList<>();
        for (NearbyDriverCandidate candidate : ranked) {
            if (zone.get().contains(candidate.getLatitude(), candidate.getLongitude())) {
                queued.add(candidate);
            } else {
                others.add(candidate);
            }
        }
        // Stable sort: drivers available since the same moment keep their ranking order.
        queued.sort(Comparator.comparing((NearbyDriverCandidate c) -> availableSince(drivers.get(c.getDriverId())),
                Comparator.nullsLast(Comparator.naturalOrder())));
        List<NearbyDriverCandidate> ordered = new ArrayList<>(queued);
        ordered.addAll(others);
        return ordered;
    }

    private static LocalDateTime availableSince(DriverEntity driver) {
        return driver == null ? null : driver.getUpdatedAt();
    }
}
