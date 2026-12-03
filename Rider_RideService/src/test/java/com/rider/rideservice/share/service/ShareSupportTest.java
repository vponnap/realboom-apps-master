package com.rider.rideservice.share.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.RideLifecycleEvent;
import com.rider.rideservice.location.dto.RideLastLocation;
import com.rider.rideservice.location.service.RideLastLocationStore;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.service.RideService;
import com.rider.rideservice.share.dto.ShareDriverInfo;
import com.rider.rideservice.share.repository.RideShareLinkRepository;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The share-link listener that ends links with the ride, the driver-info cache and the last-location cache. */
class ShareSupportTest {

    private static final Instant NOW = Instant.parse("2026-11-04T10:00:00Z");

    @SuppressWarnings("unchecked")
    private static StringRedisTemplate redis(ValueOperations<String, String> ops) {
        StringRedisTemplate redis = mock(StringRedisTemplate.class);
        when(redis.opsForValue()).thenReturn(ops);
        return redis;
    }

    private static RideLifecycleEvent event(String toStatus) {
        return RideLifecycleEvent.builder().rideId("r1").toStatus(toStatus).build();
    }

    // ── end listener ─────────────────────────────────────────────────────────

    @Test
    void listener_endsTheLinks_whenTheRideLeavesTheTrackableStatuses() {
        RideShareLinkRepository links = mock(RideShareLinkRepository.class);
        RideRequestRepository rides = mock(RideRequestRepository.class);
        RideShareLinkService shareLinks = mock(RideShareLinkService.class);
        RideRequestEntity ride = RideRequestEntity.builder().id("r1").build();
        when(links.existsNotEndedForRide("r1")).thenReturn(true);
        when(rides.findById("r1")).thenReturn(Optional.of(ride));
        ShareLinkEndListener listener = new ShareLinkEndListener(links, rides, shareLinks, Clock.fixed(NOW, ZoneOffset.UTC));

        listener.onLifecycleEvent(event("RIDE_COMPLETED"));

        verify(shareLinks).markRideEnded(ride, NOW);
    }

    @Test
    void listener_ignoresLiveStatusesAuditRowsUnknownStatusesAndRidesWithoutLinks() {
        RideShareLinkRepository links = mock(RideShareLinkRepository.class);
        RideRequestRepository rides = mock(RideRequestRepository.class);
        RideShareLinkService shareLinks = mock(RideShareLinkService.class);
        ShareLinkEndListener listener = new ShareLinkEndListener(links, rides, shareLinks, Clock.fixed(NOW, ZoneOffset.UTC));

        listener.onLifecycleEvent(event("EARLY_DROP_REQUESTED"));
        listener.onLifecycleEvent(event("RIDE_STARTED"));
        listener.onLifecycleEvent(event(null));
        listener.onLifecycleEvent(event("SOMETHING_NEW"));
        verifyNoInteractions(links, rides, shareLinks);

        listener.onLifecycleEvent(event("CANCELLED"));
        verify(rides, never()).findById(any());
    }

    @Test
    void listener_endsTheLinksOnEveryEndedStatus_butNotWhenTheRideGoesBackToSearch() {
        for (String status : List.of("RIDE_COMPLETED", "PAYMENT_PENDING", "PAYMENT_COMPLETED", "CLOSED",
                "PAYMENT_FAILED", "CANCELLED", "EXPIRED", "NO_DRIVER")) {
            RideShareLinkRepository links = mock(RideShareLinkRepository.class);
            RideRequestRepository rides = mock(RideRequestRepository.class);
            RideShareLinkService shareLinks = mock(RideShareLinkService.class);
            RideRequestEntity ride = RideRequestEntity.builder().id("r1").build();
            when(links.existsNotEndedForRide("r1")).thenReturn(true);
            when(rides.findById("r1")).thenReturn(Optional.of(ride));
            new ShareLinkEndListener(links, rides, shareLinks, Clock.fixed(NOW, ZoneOffset.UTC))
                    .onLifecycleEvent(event(status));
            verify(shareLinks).markRideEnded(ride, NOW);
        }
        for (String status : List.of("SEARCHING", "CREATED", "SCHEDULED", "DRIVER_ASSIGNED")) {
            RideShareLinkRepository links = mock(RideShareLinkRepository.class);
            RideRequestRepository rides = mock(RideRequestRepository.class);
            RideShareLinkService shareLinks = mock(RideShareLinkService.class);
            new ShareLinkEndListener(links, rides, shareLinks, Clock.fixed(NOW, ZoneOffset.UTC))
                    .onLifecycleEvent(event(status));
            verifyNoInteractions(links, rides, shareLinks);
        }
    }

    @Test
    void listener_neverFailsTheChangeThatTriggeredIt() {
        RideShareLinkRepository links = mock(RideShareLinkRepository.class);
        when(links.existsNotEndedForRide("r1")).thenThrow(new IllegalStateException("db down"));
        ShareLinkEndListener listener = new ShareLinkEndListener(links, mock(RideRequestRepository.class),
                mock(RideShareLinkService.class), Clock.fixed(NOW, ZoneOffset.UTC));

        listener.onLifecycleEvent(event("CLOSED"));
    }

    // ── driver cache ─────────────────────────────────────────────────────────

    @Test
    @SuppressWarnings("unchecked")
    void driverCache_readsDispatchOnce_thenServesTheCachedFirstNameWithoutThePhone() throws Exception {
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        RideService rideService = mock(RideService.class);
        when(rideService.lookupDriverSummary("d1")).thenReturn(new DriverSummary("d1", "Ravi Kumar", "+919999999999",
                "AUTO", "KA01", "Bajaj", "https://img", null));
        ShareDriverCache cache = new ShareDriverCache(redis(ops), new ObjectMapper(), rideService);

        ShareDriverInfo info = cache.find("d1", "org-a").orElseThrow();

        assertThat(info).isEqualTo(new ShareDriverInfo("Ravi", "https://img", "Bajaj", "KA01", "AUTO"));
        verify(ops).set(eq("ride:share:driver:org-a:d1"), anyString(), eq(Duration.ofMinutes(10)));

        when(ops.get("ride:share:driver:-:d1")).thenReturn(new ObjectMapper().writeValueAsString(info));
        assertThat(cache.find("d1", null)).contains(info);
        verify(rideService).lookupDriverSummary("d1");
    }

    @Test
    @SuppressWarnings("unchecked")
    void driverCache_unknownDriverOrRedisDown_meansNotShown() {
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        when(ops.get(anyString())).thenThrow(new IllegalStateException("redis down"));
        doThrow(new IllegalStateException("redis down")).when(ops).set(anyString(), anyString(), any(Duration.class));
        RideService rideService = mock(RideService.class);
        when(rideService.lookupDriverSummary("d2")).thenReturn(new DriverSummary("d2", " ", null, null, null, null, null, null));
        ShareDriverCache cache = new ShareDriverCache(redis(ops), new ObjectMapper(), rideService);

        assertThat(cache.find(null, "org-a")).isEmpty();
        assertThat(cache.find("d1", "org-a")).isEmpty();
        assertThat(cache.find("d2", "org-a").orElseThrow().firstName()).isNull();
    }

    // ── last location ────────────────────────────────────────────────────────

    @Test
    @SuppressWarnings("unchecked")
    void lastLocation_isStoredFor120Seconds_andReadBack() throws Exception {
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        RideLastLocationStore store = new RideLastLocationStore(redis(ops), new ObjectMapper());
        RideLastLocation loc = new RideLastLocation(1.0, 2.0, 90.0, 5L, "d1");

        store.save("r1", loc);

        verify(ops).set("ride:lastloc:r1", new ObjectMapper().writeValueAsString(loc), Duration.ofSeconds(120));
        when(ops.get("ride:lastloc:r1")).thenReturn(new ObjectMapper().writeValueAsString(loc));
        assertThat(store.find("r1", "d1")).contains(loc);
        assertThat(store.find("other", "d1")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void lastLocation_ofAPreviousDriver_isIgnoredAfterAReassignment() throws Exception {
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        RideLastLocationStore store = new RideLastLocationStore(redis(ops), new ObjectMapper());
        when(ops.get("ride:lastloc:r1")).thenReturn(new ObjectMapper().writeValueAsString(
                new RideLastLocation(1.0, 2.0, 90.0, 5L, "old-driver")));

        assertThat(store.find("r1", "new-driver")).isEmpty();
        assertThat(store.find("r1", null)).isEmpty();
        assertThat(store.find("r1", "old-driver")).isPresent();

        // an entry written before the driver id was stored is no evidence of the current driver
        when(ops.get("ride:lastloc:r1")).thenReturn("{\"lat\":1.0,\"lng\":2.0,\"timestampMs\":5}");
        assertThat(store.find("r1", "new-driver")).isEmpty();
    }

    @Test
    @SuppressWarnings("unchecked")
    void lastLocation_redisFailures_neverThrow() {
        ValueOperations<String, String> ops = mock(ValueOperations.class);
        doThrow(new IllegalStateException("down")).when(ops).set(anyString(), anyString(), any(Duration.class));
        when(ops.get(anyString())).thenReturn("{not json");
        RideLastLocationStore store = new RideLastLocationStore(redis(ops), new ObjectMapper());

        store.save("r1", new RideLastLocation(1.0, 2.0, null, 5L, "d1"));
        assertThat(store.find("r1", "d1")).isEmpty();
    }
}
