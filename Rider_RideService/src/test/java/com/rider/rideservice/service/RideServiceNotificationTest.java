package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Focused tests for the NMS notification wiring added to RideService's state-transition
 * methods (HLD critical events: driver started/completed etc.). Uses the real
 * RideStateMachine (deterministic, no mocking needed) so the transition itself is genuine,
 * and mocks NmsServiceClient to prove (a) a successful transition fires exactly one notify()
 * call with the right event/recipient, and (b) an NMS failure never propagates out of the
 * ride-state transition — mirroring RideServiceDriverSummaryTest's
 * "Dispatch unreachable still returns null/doesn't throw" style.
 */
class RideServiceNotificationTest {

    private static final String RIDE_ID = "ride-1";
    private static final String CUSTOMER_ID = "cust-1";

    private RideRequestRepository rideRequestRepository;
    private RideLockService rideLockService;
    private NmsServiceClient nmsServiceClient;
    private RideService rideService;

    @BeforeEach
    void setUp() {
        rideRequestRepository = mock(RideRequestRepository.class);
        rideLockService = mock(RideLockService.class);
        nmsServiceClient = mock(NmsServiceClient.class);

        when(rideLockService.withLock(eq(RIDE_ID), any()))
                .thenAnswer(invocation -> ((java.util.function.Supplier<?>) invocation.getArgument(1)).get());
        when(rideRequestRepository.save(any(RideRequestEntity.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        rideService = new RideService(
                rideRequestRepository,
                mock(TripHistoryRepository.class),
                new RideStateMachine(),
                mock(RideLifecycleLogger.class),
                rideLockService,
                mock(RideEventPublisher.class),
                mock(PricingServiceClient.class),
                mock(DispatchServiceClient.class),
                mock(LocationServiceClient.class),
                nmsServiceClient,
                mock(RideSettings.class),
                mock(EventBusPublisher.class)
        );
    }

    private RideRequestEntity rideAt(RideStatus status) {
        return RideRequestEntity.builder()
                .id(RIDE_ID)
                .customerId(CUSTOMER_ID)
                .otp("4321")
                .status(status)
                .build();
    }

    @Test
    void startRide_notifiesCustomer_withRideStartedEvent() {
        when(rideRequestRepository.findById(RIDE_ID))
                .thenReturn(Optional.of(rideAt(RideStatus.DRIVER_AT_PICKUP)));

        rideService.startRide(RIDE_ID, "4321");

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nmsServiceClient).notify(captor.capture());
        NotificationRequest sent = captor.getValue();
        assertEquals("RIDE_STARTED", sent.getEvent());
        assertNotNull(sent.getUserIds());
        assertEquals(1, sent.getUserIds().size());
        assertEquals(CUSTOMER_ID, sent.getUserIds().get(0));
    }

    @Test
    void startRide_notificationCarriesOrigin_forTheCommunicationLog() {
        when(rideRequestRepository.findById(RIDE_ID))
                .thenReturn(Optional.of(rideAt(RideStatus.DRIVER_AT_PICKUP)));

        rideService.startRide(RIDE_ID, "4321");

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nmsServiceClient).notify(captor.capture());
        NotificationRequest sent = captor.getValue();
        assertEquals(RideNotificationConstants.NMS_SOURCE_SERVICE, sent.getSourceService());
        assertEquals("RIDE_STARTED", sent.getEventCode());
        assertEquals(RideNotificationConstants.NMS_ENTITY_TYPE_RIDE, sent.getEntityType());
        assertEquals(RIDE_ID, sent.getEntityId());
        assertEquals(CUSTOMER_ID, sent.getTriggeringUserId());
    }

    @Test
    void assignDriver_notifiesCustomer_withDriverAssignedEventAndDriverIdVariable() {
        when(rideRequestRepository.findById(RIDE_ID))
                .thenReturn(Optional.of(rideAt(RideStatus.SEARCHING)));

        rideService.assignDriver(RIDE_ID, "drv-9");

        ArgumentCaptor<NotificationRequest> captor = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(nmsServiceClient).notify(captor.capture());
        NotificationRequest sent = captor.getValue();
        assertEquals("DRIVER_ASSIGNED", sent.getEvent());
        assertEquals(CUSTOMER_ID, sent.getUserIds().get(0));
        assertEquals("drv-9", sent.getVariables().get("driverId"));
    }

    @Test
    void startRide_nmsUnavailable_doesNotFailRideTransition() {
        when(rideRequestRepository.findById(RIDE_ID))
                .thenReturn(Optional.of(rideAt(RideStatus.DRIVER_AT_PICKUP)));
        doThrow(new RuntimeException("NMS service unreachable"))
                .when(nmsServiceClient).notify(any(NotificationRequest.class));

        RideRequestEntity result = assertDoesNotThrow(() -> rideService.startRide(RIDE_ID, "4321"));

        assertNotNull(result);
        assertEquals(RideStatus.RIDE_STARTED, result.getStatus());
        // The transition committed and was returned successfully even though notify() threw —
        // proving the failure was swallowed rather than propagated.
        verify(nmsServiceClient).notify(any(NotificationRequest.class));
    }
}
