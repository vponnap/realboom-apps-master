package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.dto.ActiveRideResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Focused tests for RideService.findActiveRide — backs GET /rides/active, the inter-service
 * check Rider_CustomerService's account-deletion safety guard relies on. Mirrors the
 * direct-construction-with-mocked-collaborators style of RideServiceDriverSummaryTest.
 */
class RideServiceActiveRideTest {

    private RideRequestRepository rideRequestRepository;
    private RideService rideService;

    @BeforeEach
    void setUp() {
        rideRequestRepository = mock(RideRequestRepository.class);
        rideService = new RideService(
                rideRequestRepository,
                mock(TripHistoryRepository.class),
                mock(RideStateMachine.class),
                mock(RideLifecycleLogger.class),
                mock(RideLockService.class),
                mock(RideEventPublisher.class),
                mock(PricingServiceClient.class),
                mock(DispatchServiceClient.class),
                mock(LocationServiceClient.class),
                mock(NmsServiceClient.class),
                mock(RideSettings.class),
                mock(EventBusPublisher.class)
        );
    }

    @Test
    void findActiveRide_rideInActiveStatus_returnsTrueWithRideId() {
        RideRequestEntity ride = RideRequestEntity.builder()
                .id("ride-1")
                .customerId("cust-1")
                .status(RideStatus.RIDE_STARTED)
                .build();
        when(rideRequestRepository.findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(eq("cust-1"), anyList()))
                .thenReturn(Optional.of(ride));

        ActiveRideResponse response = rideService.findActiveRide("cust-1");

        assertTrue(response.hasActiveRide());
        assertEquals("ride-1", response.rideId());
    }

    @Test
    void findActiveRide_onlyTerminalStatusRide_returnsFalse() {
        // Repository query itself excludes terminal statuses, so a customer whose only ride
        // is CLOSED/CANCELLED/EXPIRED/NO_DRIVER/PAYMENT_FAILED yields no match — simulate that
        // by having the mocked query return empty.
        when(rideRequestRepository.findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(eq("cust-2"), anyList()))
                .thenReturn(Optional.empty());

        ActiveRideResponse response = rideService.findActiveRide("cust-2");

        assertFalse(response.hasActiveRide());
        assertNull(response.rideId());
    }

    @Test
    void findActiveRide_noRidesAtAll_returnsFalse() {
        when(rideRequestRepository.findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(eq("cust-3"), anyList()))
                .thenReturn(Optional.empty());

        ActiveRideResponse response = rideService.findActiveRide("cust-3");

        assertFalse(response.hasActiveRide());
        assertNull(response.rideId());
    }

    @Test
    void findActiveRide_passesTerminalStatusesToRepository() {
        when(rideRequestRepository.findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(eq("cust-4"), anyList()))
                .thenReturn(Optional.empty());

        rideService.findActiveRide("cust-4");

        // Verifies the "focused query" excludes exactly the documented terminal statuses,
        // rather than fetching everything and filtering in Java.
        org.mockito.ArgumentCaptor<List> captor = org.mockito.ArgumentCaptor.forClass(List.class);
        org.mockito.Mockito.verify(rideRequestRepository)
                .findFirstByCustomerIdAndStatusNotInOrderByCreatedAtDesc(eq("cust-4"), captor.capture());
        assertTrue(captor.getValue().containsAll(List.of(
                RideStatus.CLOSED, RideStatus.CANCELLED, RideStatus.EXPIRED,
                RideStatus.NO_DRIVER, RideStatus.PAYMENT_FAILED)));
    }
}
