package com.rider.rideservice.location.service;

import com.rider.rideservice.activeride.ActiveRideCache;
import com.rider.rideservice.activeride.ActiveRideLookupService;
import com.rider.rideservice.activeride.RideAccessSnapshot;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.location.dto.DriverLocationPingRequest;
import com.rider.rideservice.location.dto.DriverLocationUpdate;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.shared.exception.NotFoundException;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import com.rider.rideservice.websocket.WebSocketRelayPublisher;
import org.springframework.security.access.AccessDeniedException;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

class DriverLocationRelayServiceTest {

    private RideRequestRepository rideRequestRepository;
    private WebSocketRelayPublisher webSocketRelayPublisher;
    private ActiveRideCache cache;
    private RideLastLocationStore lastLocationStore;
    private DriverLocationRelayService relayService;
    private com.rider.rideservice.service.DriverNearbyService nearby;

    private static final String RIDE_ID = "ride-1";
    private static final String CUSTOMER_ID = "cust-1";
    private static final String DRIVER_ID = "drv-1";

    @BeforeEach
    void setUp() {
        rideRequestRepository = mock(RideRequestRepository.class);
        webSocketRelayPublisher = mock(WebSocketRelayPublisher.class);
        cache = mock(ActiveRideCache.class);
        when(cache.findRide(any())).thenReturn(Optional.empty());
        ActiveRideLookupService lookup = new ActiveRideLookupService(
                mock(jakarta.persistence.EntityManager.class), rideRequestRepository, cache);
        lastLocationStore = mock(RideLastLocationStore.class);
        nearby = mock(com.rider.rideservice.service.DriverNearbyService.class);
        relayService = new DriverLocationRelayService(lookup, webSocketRelayPublisher, lastLocationStore,
                java.time.Clock.fixed(java.time.Instant.ofEpochMilli(1_700_000_000_000L), java.time.ZoneOffset.UTC),
                nearby);
    }

    private void mockRide(RideStatus status) {
        RideRequestEntity ride = RideRequestEntity.builder()
                .id(RIDE_ID)
                .customerId(CUSTOMER_ID)
                .driverId(DRIVER_ID)
                .status(status)
                .build();
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));
    }

    @Test
    void relay_rejectsCustomerPublisher() {
        mockRide(RideStatus.RIDE_STARTED);
        AuthPrincipal customer = new AuthPrincipal(CUSTOMER_ID, "CUSTOMER");
        DriverLocationPingRequest request = new DriverLocationPingRequest(12.9, 77.6, 90.0, 40.0);

        assertThrows(AccessDeniedException.class, () -> relayService.relay(RIDE_ID, customer, request));
        verifyNoInteractions(webSocketRelayPublisher);
        verifyNoInteractions(lastLocationStore);
    }

    @Test
    void relay_rejectsWrongDriverPublisher() {
        mockRide(RideStatus.RIDE_STARTED);
        AuthPrincipal otherDriver = new AuthPrincipal("some-other-driver", "DRIVER");
        DriverLocationPingRequest request = new DriverLocationPingRequest(12.9, 77.6, null, null);

        assertThrows(AccessDeniedException.class, () -> relayService.relay(RIDE_ID, otherDriver, request));
        verifyNoInteractions(webSocketRelayPublisher);
    }

    @Test
    void relay_rejectsWhenRideNotInTrackingWindow() {
        mockRide(RideStatus.SEARCHING);
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");
        DriverLocationPingRequest request = new DriverLocationPingRequest(12.9, 77.6, null, null);

        assertThrows(BookingException.class, () -> relayService.relay(RIDE_ID, driver, request));
        verifyNoInteractions(webSocketRelayPublisher);
    }

    @Test
    void relay_unknownRide_throwsNotFound() {
        when(rideRequestRepository.findById("missing")).thenReturn(Optional.empty());
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");
        DriverLocationPingRequest request = new DriverLocationPingRequest(12.9, 77.6, null, null);

        assertThrows(NotFoundException.class, () -> relayService.relay("missing", driver, request));
    }

    @Test
    void relay_publishesForAssignedDriver_whenDriverAssigned() {
        mockRide(RideStatus.DRIVER_ASSIGNED);
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");
        DriverLocationPingRequest request = new DriverLocationPingRequest(12.91, 77.61, 180.0, 35.5);

        DriverLocationUpdate update = relayService.relay(RIDE_ID, driver, request);

        assertEquals(RIDE_ID, update.rideId());
        assertEquals(12.91, update.lat());
        assertEquals(77.61, update.lng());
        assertEquals(180.0, update.headingDegrees());
        assertEquals(35.5, update.speedKmh());
        assertNotNull(update.timestamp());

        verify(webSocketRelayPublisher).relay(eq("/topic/rides/" + RIDE_ID + "/location"), eq(update));
        // kept for the public tracking page: position, heading and the relay time
        verify(lastLocationStore).save(RIDE_ID, new com.rider.rideservice.location.dto.RideLastLocation(
                12.91, 77.61, 180.0, 1_700_000_000_000L, DRIVER_ID));
    }

    @Test
    void relay_isStillAllowedWhileAnEarlyDropWaitsForTheRider() {
        mockRide(RideStatus.EARLY_DROP_REQUESTED);
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");

        relayService.relay(RIDE_ID, driver, new DriverLocationPingRequest(12.93, 77.63, null, null));

        verify(webSocketRelayPublisher).relay(eq("/topic/rides/" + RIDE_ID + "/location"), any(DriverLocationUpdate.class));
        verify(lastLocationStore).save(eq(RIDE_ID), any());
    }

    @Test
    void relay_publishesForAssignedDriver_whenRideStarted() {
        // Wider window than call signaling (which stops at DRIVER_AT_PICKUP): location tracking
        // is still relevant once the trip itself has started.
        mockRide(RideStatus.RIDE_STARTED);
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");
        DriverLocationPingRequest request = new DriverLocationPingRequest(12.92, 77.62, null, null);

        DriverLocationUpdate update = relayService.relay(RIDE_ID, driver, request);

        assertEquals(RIDE_ID, update.rideId());
        verify(webSocketRelayPublisher).relay(eq("/topic/rides/" + RIDE_ID + "/location"), any(DriverLocationUpdate.class));
    }

    @Test
    void relay_usesTheCachedSnapshotWithoutReadingTheRide() {
        when(cache.findRide(RIDE_ID)).thenReturn(Optional.of(
                new RideAccessSnapshot(RIDE_ID, RideStatus.DRIVER_ARRIVING, CUSTOMER_ID, DRIVER_ID, null)));
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");

        relayService.relay(RIDE_ID, driver, new DriverLocationPingRequest(12.9, 77.6, null, null));

        verify(rideRequestRepository, never()).findById(any());
        verify(webSocketRelayPublisher).relay(eq("/topic/rides/" + RIDE_ID + "/location"), any(DriverLocationUpdate.class));
    }

    @Test
    void relay_cachedSnapshotStillEnforcesDriverAndStatus() {
        when(cache.findRide(RIDE_ID)).thenReturn(Optional.of(
                new RideAccessSnapshot(RIDE_ID, RideStatus.RIDE_COMPLETED, CUSTOMER_ID, DRIVER_ID, null)));
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER");
        AuthPrincipal other = new AuthPrincipal("other", "DRIVER");
        DriverLocationPingRequest request = new DriverLocationPingRequest(12.9, 77.6, null, null);

        assertThrows(BookingException.class, () -> relayService.relay(RIDE_ID, driver, request));
        assertThrows(AccessDeniedException.class, () -> relayService.relay(RIDE_ID, other, request));
        verifyNoInteractions(webSocketRelayPublisher);
    }

    @Test
    void relay_firstPingCachesTheSnapshot() {
        mockRide(RideStatus.RIDE_STARTED);

        relayService.relay(RIDE_ID, new AuthPrincipal(DRIVER_ID, "DRIVER"), new DriverLocationPingRequest(1.0, 2.0, null, null));

        verify(cache).putRide(new RideAccessSnapshot(RIDE_ID, RideStatus.RIDE_STARTED, CUSTOMER_ID, DRIVER_ID, null));
    }

    @Test
    void relay_handsEveryAcceptedPingToTheNearbyCheck() {
        RideAccessSnapshot snapshot = new RideAccessSnapshot(RIDE_ID, RideStatus.DRIVER_ARRIVING, CUSTOMER_ID, DRIVER_ID,
                "org-a", 12.97, 77.59, "BLR", false);
        when(cache.findRide(RIDE_ID)).thenReturn(Optional.of(snapshot));

        relayService.relay(RIDE_ID, new AuthPrincipal(DRIVER_ID, "DRIVER", "org-a"),
                new DriverLocationPingRequest(12.971, 77.591, null, null));

        verify(nearby).onDriverPing(snapshot, 12.971, 77.591);
    }

    @Test
    void relay_refusedPingNeverReachesTheNearbyCheck() {
        mockRide(RideStatus.RIDE_COMPLETED);

        assertThrows(BookingException.class, () -> relayService.relay(RIDE_ID, new AuthPrincipal(DRIVER_ID, "DRIVER"),
                new DriverLocationPingRequest(1.0, 2.0, null, null)));

        verifyNoInteractions(nearby);
    }
}
