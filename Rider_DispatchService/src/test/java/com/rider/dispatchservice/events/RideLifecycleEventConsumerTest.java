package com.rider.dispatchservice.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.dispatchservice.client.RideServiceClient;
import com.rider.dispatchservice.client.dto.RideDetails;
import com.rider.dispatchservice.dispatch.service.DispatchService;
import com.rider.dispatchservice.driver.model.DriverStatus;
import com.rider.dispatchservice.driver.repository.DriverRepository;
import com.rider.dispatchservice.driver.service.DriverCacheService;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class RideLifecycleEventConsumerTest {

    private final DispatchService dispatch = mock(DispatchService.class);
    private final RideServiceClient rides = mock(RideServiceClient.class);
    private final DriverRepository drivers = mock(DriverRepository.class);
    private final DriverCacheService cache = mock(DriverCacheService.class);
    private final JdbcTemplate jdbc = mock(JdbcTemplate.class);
    private RideLifecycleEventConsumer consumer;

    @BeforeEach
    void setUp() {
        consumer = new RideLifecycleEventConsumer(dispatch, rides, drivers, cache, new ObjectMapper(), jdbc,
                Clock.fixed(Instant.parse("2026-10-10T17:00:00Z"), ZoneOffset.UTC));
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(1);
        RideDetails ride = new RideDetails();
        ride.setDriverId("d1");
        when(rides.getRide("r1")).thenReturn(ride);
        when(drivers.transitionStatus(eq("d1"), eq(DriverStatus.BUSY), eq(DriverStatus.AVAILABLE), any())).thenReturn(1);
        when(drivers.findById("d1")).thenReturn(Optional.empty());
    }

    @Test
    void cancelledRideFreesItsBusyDriver() throws Exception {
        consumer.onRideLifecycle("{\"eventId\":\"e1\",\"rideId\":\"r1\",\"toStatus\":\"CANCELLED\"}");

        verify(drivers).transitionStatus(eq("d1"), eq(DriverStatus.BUSY), eq(DriverStatus.AVAILABLE), any());
        verify(dispatch).closeOffersForEndedRide("r1", "CANCELLED");
    }

    @Test
    void aDriverNamedOnTheEventIsFreedWithoutAskingRide() throws Exception {
        consumer.onRideLifecycle("{\"eventId\":\"e4\",\"rideId\":\"r1\",\"toStatus\":\"CANCELLED\",\"driverId\":\"d1\"}");

        verify(drivers).transitionStatus(eq("d1"), eq(DriverStatus.BUSY), eq(DriverStatus.AVAILABLE), any());
        verifyNoInteractions(rides);
    }

    @Test
    void anEventWhoseDriverIsNullStillAsksRide() throws Exception {
        consumer.onRideLifecycle("{\"eventId\":\"e5\",\"rideId\":\"r1\",\"toStatus\":\"CANCELLED\",\"driverId\":null}");

        verify(rides).getRide("r1");
        verify(drivers).transitionStatus(eq("d1"), eq(DriverStatus.BUSY), eq(DriverStatus.AVAILABLE), any());
    }

    @Test
    void anOutageDuringTheLookupOfAnOlderEventStillFailsTheMessageSoItIsRetried() {
        when(rides.getRide("r1")).thenThrow(new com.railcab.resilient.DownstreamUnavailableException(
                "ride-service", com.railcab.resilient.DownstreamUnavailableException.Reason.TIMEOUT, null));

        org.assertj.core.api.Assertions.assertThatThrownBy(() ->
                consumer.onRideLifecycle("{\"eventId\":\"e6\",\"rideId\":\"r1\",\"toStatus\":\"CANCELLED\"}"))
                .isInstanceOf(com.railcab.resilient.DownstreamUnavailableException.class);
    }

    @Test
    void midTripStatusDoesNotFreeTheDriver() throws Exception {
        consumer.onRideLifecycle("{\"eventId\":\"e2\",\"rideId\":\"r1\",\"toStatus\":\"RIDE_STARTED\"}");

        verifyNoInteractions(dispatch, rides, drivers);
    }

    @Test
    void replayedEventIsIgnored() throws Exception {
        when(jdbc.update(anyString(), any(Object[].class))).thenReturn(0);

        consumer.onRideLifecycle("{\"eventId\":\"e1\",\"rideId\":\"r1\",\"toStatus\":\"CANCELLED\"}");

        verify(drivers, never()).transitionStatus(anyString(), any(), any(), any());
    }

    @Test
    void rideWithoutDriverIsIgnored() throws Exception {
        when(rides.getRide("r2")).thenReturn(new RideDetails());

        consumer.onRideLifecycle("{\"eventId\":\"e3\",\"rideId\":\"r2\",\"toStatus\":\"NO_DRIVER\"}");

        verify(drivers, never()).transitionStatus(anyString(), any(), any(), any());
    }
}
