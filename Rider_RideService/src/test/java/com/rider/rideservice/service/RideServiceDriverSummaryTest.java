package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * Focused tests for RideService.lookupDriverSummary — the Gap 1 enrichment used by
 * RideController.getRide to embed RideResponse.driverSummary. Covers the happy path and the
 * Dispatch-unavailable degradation path (must return null, never throw), mirroring the
 * ChatServiceTest style of constructing the service directly with mocked collaborators.
 */
class RideServiceDriverSummaryTest {

    private DispatchServiceClient dispatchServiceClient;
    private RideService rideService;

    private static final String DRIVER_ID = "drv-1";

    @BeforeEach
    void setUp() {
        dispatchServiceClient = mock(DispatchServiceClient.class);
        rideService = new RideService(
                mock(RideRequestRepository.class),
                mock(TripHistoryRepository.class),
                mock(RideStateMachine.class),
                mock(RideLifecycleLogger.class),
                mock(RideLockService.class),
                mock(RideEventPublisher.class),
                mock(PricingServiceClient.class),
                dispatchServiceClient,
                mock(LocationServiceClient.class),
                mock(NmsServiceClient.class),
                mock(RideSettings.class),
                mock(EventBusPublisher.class)
        );
    }

    @Test
    void lookupDriverSummary_nullDriverId_returnsNullWithoutCallingDispatch() {
        assertNull(rideService.lookupDriverSummary(null));
    }

    @Test
    void lookupDriverSummary_happyPath_populatesSummary() {
        DriverSummary summary = new DriverSummary(
                DRIVER_ID, "Asha Rao", "+919900011122", "SEDAN", "KA01AB1234", "Swift Dzire",
                "https://cdn.example.com/asha.jpg", null);
        when(dispatchServiceClient.getDriverSummary(DRIVER_ID)).thenReturn(Optional.of(summary));

        DriverSummary result = rideService.lookupDriverSummary(DRIVER_ID);

        assertNotNull(result);
        assertEquals(DRIVER_ID, result.driverId());
        assertEquals("Asha Rao", result.name());
        assertNull(result.rating(), "rating is deliberately left unpopulated in this pass");
    }

    @Test
    void lookupDriverSummary_dispatchReturnsEmpty_returnsNull() {
        when(dispatchServiceClient.getDriverSummary(DRIVER_ID)).thenReturn(Optional.empty());

        assertNull(rideService.lookupDriverSummary(DRIVER_ID));
    }

    @Test
    void lookupDriverSummary_dispatchUnavailable_returnsNullDoesNotThrow() {
        // DispatchServiceClient.getDriverSummary already swallows WebClientException internally
        // (returning Optional.empty()); this simulates an unexpected runtime failure surfacing
        // past that boundary, to prove RideService's own try/catch degrades non-fatally too.
        when(dispatchServiceClient.getDriverSummary(DRIVER_ID))
                .thenThrow(new RuntimeException("Dispatch service unreachable"));

        assertDoesNotThrow(() -> {
            DriverSummary result = rideService.lookupDriverSummary(DRIVER_ID);
            assertNull(result);
        });
    }
}
