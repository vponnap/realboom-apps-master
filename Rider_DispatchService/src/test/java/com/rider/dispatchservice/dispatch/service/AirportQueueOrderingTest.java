package com.rider.dispatchservice.dispatch.service;

import com.railcab.configclient.city.GeoPoint;
import com.rider.dispatchservice.dispatch.dto.NearbyDriverCandidate;
import com.rider.dispatchservice.driver.model.DriverEntity;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AirportQueueOrderingTest {

    private static final LocalDateTime T0 = LocalDateTime.of(2026, 1, 1, 9, 0);

    private final DispatchSettings settings = mock(DispatchSettings.class);
    private final QueueZoneDirectory directory = mock(QueueZoneDirectory.class);
    private final AirportQueueOrdering ordering = new AirportQueueOrdering(settings, directory);
    private final Map<String, DriverEntity> drivers = new HashMap<>();

    /** Zone covering lat/lng 0..1. */
    private static final QueueZone ZONE = new QueueZone("z", "Airport",
            List.of(new GeoPoint(0, 0), new GeoPoint(0, 1), new GeoPoint(1, 1), new GeoPoint(1, 0)));

    @BeforeEach
    void setUp() {
        when(settings.airportQueueEnabled("HYD", "org-a")).thenReturn(true);
        when(directory.queueZones("HYD", "org-a")).thenReturn(Optional.of(List.of(ZONE)));
    }

    private NearbyDriverCandidate candidate(String id, double lat, LocalDateTime availableSince) {
        if (availableSince != null) {
            drivers.put(id, DriverEntity.builder().id(id).updatedAt(availableSince).build());
        }
        return NearbyDriverCandidate.builder().driverId(id).latitude(lat).longitude(0.5).build();
    }

    private static List<String> ids(List<NearbyDriverCandidate> candidates) {
        return candidates.stream().map(NearbyDriverCandidate::getDriverId).toList();
    }

    private List<NearbyDriverCandidate> ranked() {
        return List.of(
                candidate("out-1", 5.0, T0.minusHours(3)),
                candidate("in-new", 0.5, T0.plusMinutes(30)),
                candidate("out-2", 6.0, T0),
                candidate("in-unknown", 0.6, null),
                candidate("in-old", 0.4, T0),
                candidate("in-old-2", 0.3, T0));
    }

    @Test
    void pickupInTheZone_queueFirstLongestWaitingFirstThenTheRestInRankingOrder() {
        List<NearbyDriverCandidate> ordered = ordering.order(ranked(), drivers, 0.5, 0.5, "HYD", "org-a");

        // same "available since": ranking order kept; no time: last of the queue
        assertThat(ids(ordered)).containsExactly("in-old", "in-old-2", "in-new", "in-unknown", "out-1", "out-2");
    }

    @Test
    void pickupOutsideEveryZone_keepsTheRanking() {
        List<NearbyDriverCandidate> ranked = ranked();

        assertThat(ordering.order(ranked, drivers, 5.0, 5.0, "HYD", "org-a")).isSameAs(ranked);
    }

    @Test
    void queueOff_keepsTheRankingWithoutAskingForZones() {
        List<NearbyDriverCandidate> ranked = ranked();

        assertThat(ordering.order(ranked, drivers, 0.5, 0.5, "BLR", "org-a")).isSameAs(ranked);
        verify(directory, never()).queueZones(any(), any());
    }

    @Test
    void zonesNotKnown_pricingOutage_keepsTheRanking() {
        when(directory.queueZones("HYD", "org-a")).thenReturn(Optional.empty());
        List<NearbyDriverCandidate> ranked = ranked();

        assertThat(ordering.order(ranked, drivers, 0.5, 0.5, "HYD", "org-a")).isSameAs(ranked);
    }

    @Test
    void noCandidates_isAnsweredWithoutReadingSettings() {
        assertThat(ordering.order(List.of(), drivers, 0.5, 0.5, "HYD", "org-a")).isEmpty();
        verify(settings, never()).airportQueueEnabled(any(), any());
    }
}
