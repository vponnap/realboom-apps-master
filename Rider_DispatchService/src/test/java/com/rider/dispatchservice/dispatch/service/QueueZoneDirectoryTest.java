package com.rider.dispatchservice.dispatch.service;

import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.dispatchservice.client.PricingServiceClient;
import com.rider.dispatchservice.client.dto.PricingGeoZone;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class QueueZoneDirectoryTest {

    private static final Instant START = Instant.parse("2026-01-01T10:00:00Z");

    private final PricingServiceClient pricing = mock(PricingServiceClient.class);
    private Instant now = START;
    private final Clock clock = new Clock() {
        @Override
        public ZoneOffset getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }
    };
    private final QueueZoneDirectory directory = new QueueZoneDirectory(pricing, clock);

    private static List<List<Double>> square() {
        return List.of(List.of(0.0, 0.0), List.of(0.0, 1.0), List.of(1.0, 1.0), List.of(1.0, 0.0));
    }

    private static PricingGeoZone zone(String id, Boolean queue, Boolean active, List<List<Double>> polygon) {
        return new PricingGeoZone(id, id, "AIRPORT", "HYD", polygon, queue, active);
    }

    @Test
    void keepsOnlyActiveQueueZonesWithAUsableBoundary() {
        when(pricing.findGeoZones("HYD", "org-a")).thenReturn(Arrays.asList(
                zone("queue", true, true, square()),
                zone("queue-active-unknown", true, null, square()),
                zone("no-queue", false, true, square()),
                zone("queue-unknown", null, true, square()),
                zone("inactive", true, false, square()),
                zone("no-boundary", true, true, null),
                zone("bad-points", true, true, Arrays.asList(List.of(0.0, 0.0), List.of(1.0), null,
                        Arrays.asList(null, 1.0), List.of(95.0, 1.0), List.of(1.0, 1.0))),
                null));

        Optional<List<QueueZone>> zones = directory.queueZones("HYD", "org-a");

        assertThat(zones).isPresent();
        assertThat(zones.get()).extracting(QueueZone::id).containsExactly("queue", "queue-active-unknown");
        assertThat(zones.get().get(0).contains(0.5, 0.5)).isTrue();
        assertThat(zones.get().get(0).contains(2.0, 0.5)).isFalse();
    }

    @Test
    void cachesPerOrganizationAndCityForSixtySeconds() {
        when(pricing.findGeoZones("HYD", "org-a")).thenReturn(List.of(zone("a", true, true, square())));
        when(pricing.findGeoZones("HYD", "org-b")).thenReturn(List.of());

        directory.queueZones("HYD", "org-a");
        now = START.plus(Duration.ofSeconds(59));
        assertThat(directory.queueZones("HYD", "org-a").orElseThrow()).hasSize(1);
        // another organization in the same city is a separate entry, never the first one's zones
        assertThat(directory.queueZones("HYD", "org-b").orElseThrow()).isEmpty();
        verify(pricing, times(1)).findGeoZones("HYD", "org-a");

        now = START.plus(DispatchConstants.GEO_ZONE_CACHE_TTL);
        directory.queueZones("HYD", "org-a");
        verify(pricing, times(2)).findGeoZones("HYD", "org-a");
    }

    @Test
    void noCityOrOrganization_isItsOwnEntry() {
        when(pricing.findGeoZones(null, null)).thenReturn(List.of());

        assertThat(directory.queueZones(null, null)).contains(List.of());
        assertThat(directory.queueZones(null, null)).contains(List.of());
        verify(pricing, times(1)).findGeoZones(null, null);

        directory.invalidateAll();
        directory.queueZones(null, null);
        verify(pricing, times(2)).findGeoZones(null, null);
    }

    @Test
    void pricingOutage_isNotKnownAndIsNotCached() {
        when(pricing.findGeoZones("HYD", "org-a"))
                .thenThrow(new DownstreamUnavailableException("pricing-service",
                        DownstreamUnavailableException.Reason.TIMEOUT, null))
                .thenReturn(List.of(zone("a", true, true, square())));

        assertThat(directory.queueZones("HYD", "org-a")).isEmpty();
        assertThat(directory.queueZones("HYD", "org-a").orElseThrow()).hasSize(1);
        verify(pricing, times(2)).findGeoZones("HYD", "org-a");
    }
}
