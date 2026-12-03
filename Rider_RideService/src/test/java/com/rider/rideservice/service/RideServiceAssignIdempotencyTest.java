package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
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

import java.time.LocalDateTime;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Dispatch retries assign-driver then accept on transient failure, so on this side repeating either
 * for the same driver must be a no-op success: no second transition, no regenerated pickup OTP, and no
 * second DRIVER_ASSIGNED notification.
 */
class RideServiceAssignIdempotencyTest {

    private static final String RIDE_ID = "ride-1";

    private RideRequestRepository rideRequestRepository;
    private RideService rideService;

    @BeforeEach
    void setUp() {
        rideRequestRepository = mock(RideRequestRepository.class);
        RideLockService rideLockService = mock(RideLockService.class);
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
                mock(NmsServiceClient.class),
                new RideSettings(new RideServiceProperties(null, null, null, null, new RideServiceProperties.StartOtp(5, 10))),
                mock(EventBusPublisher.class));
    }

    private RideRequestEntity ride(RideStatus status, String driverId, String otp) {
        return RideRequestEntity.builder().id(RIDE_ID).customerId("cust-1")
                .status(status).driverId(driverId).otp(otp).build();
    }

    @Test
    void assignDriver_repeatForSameDriverOnAssignedRide_isNoOpAndKeepsOtp() {
        RideRequestEntity ride = ride(RideStatus.DRIVER_ASSIGNED, "drv-1", "4321");
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.assignDriver(RIDE_ID, "drv-1");

        assertThat(result.getStatus()).isEqualTo(RideStatus.DRIVER_ASSIGNED);
        assertThat(result.getOtp()).isEqualTo("4321");
        verify(rideRequestRepository, never()).save(any());
    }

    @Test
    void assignDriver_repeatForSameDriverOnAcceptedRide_isNoOp() {
        RideRequestEntity ride = ride(RideStatus.DRIVER_ACCEPTED, "drv-1", "4321");
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.assignDriver(RIDE_ID, "drv-1");

        assertThat(result.getStatus()).isEqualTo(RideStatus.DRIVER_ACCEPTED);
        verify(rideRequestRepository, never()).save(any());
    }

    @Test
    void accept_onAlreadyAcceptedRide_isNoOpSuccess() {
        RideRequestEntity ride = ride(RideStatus.DRIVER_ACCEPTED, "drv-1", "4321");
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.driverAccept(RIDE_ID);

        assertThat(result.getStatus()).isEqualTo(RideStatus.DRIVER_ACCEPTED);
        verify(rideRequestRepository, never()).save(any());
    }

    @Test
    void accept_afterAssignWhoseAcceptWasLost_completesTheHalfAssignedRide() {
        RideRequestEntity ride = ride(RideStatus.DRIVER_ASSIGNED, "drv-1", "4321");
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));

        RideRequestEntity result = rideService.driverAccept(RIDE_ID);

        assertThat(result.getStatus()).isEqualTo(RideStatus.DRIVER_ACCEPTED);
    }
}
