package com.rider.rideservice.service;

import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * The long-pickup fee is part of the estimated fare exactly once per assignment: a repeat for the same driver adds
 * nothing, a new driver after a decline replaces the previous driver's fee, and no fee removes the old one.
 */
class RideServiceLongPickupFeeTest {

    private static final String RIDE_ID = "ride-1";

    private RideRequestRepository repo;
    private RideLifecycleLogger logger;
    private RideService service;

    @BeforeEach
    void setUp() {
        repo = mock(RideRequestRepository.class);
        logger = mock(RideLifecycleLogger.class);
        RideLockService lock = mock(RideLockService.class);
        when(lock.withLock(eq(RIDE_ID), any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        when(repo.save(any(RideRequestEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        service = new RideService(repo, mock(TripHistoryRepository.class), new RideStateMachine(), logger, lock,
                mock(RideEventPublisher.class), mock(PricingServiceClient.class), mock(DispatchServiceClient.class),
                mock(LocationServiceClient.class), mock(NmsServiceClient.class),
                new RideSettings(new RideServiceProperties(null, null, null, null, null)),
                mock(EventBusPublisher.class));
    }

    private RideRequestEntity searching(String fare, String previousFee) {
        RideRequestEntity ride = RideRequestEntity.builder().id(RIDE_ID).customerId("c1").status(RideStatus.SEARCHING)
                .estimatedFare(fare != null ? new BigDecimal(fare) : null)
                .longPickupFee(previousFee != null ? new BigDecimal(previousFee) : null).build();
        when(repo.findById(RIDE_ID)).thenReturn(Optional.of(ride));
        return ride;
    }

    @Test
    void firstAssignment_addsTheFeeToTheFareAndLogsIt() {
        searching("200.00", null);

        RideRequestEntity ride = service.assignDriver(RIDE_ID, "drv-1", new BigDecimal("40"));

        assertThat(ride.getEstimatedFare()).isEqualByComparingTo("240.00");
        assertThat(ride.getLongPickupFee()).isEqualByComparingTo("40.00");
        verify(logger).log(eq(RIDE_ID), eq("driver_assigned"), eq(RideStatus.SEARCHING), eq(RideStatus.DRIVER_ASSIGNED),
                eq("drv-1"), eq("SYSTEM"), eq(Map.of("driverId", "drv-1", "longPickupFee", new BigDecimal("40.00"))));
    }

    @Test
    void sameDriverTwice_addsTheFeeOnce() {
        searching("200.00", null);
        RideRequestEntity first = service.assignDriver(RIDE_ID, "drv-1", new BigDecimal("40"));

        RideRequestEntity again = service.assignDriver(RIDE_ID, "drv-1", new BigDecimal("40"));

        assertThat(again).isSameAs(first);
        assertThat(again.getEstimatedFare()).isEqualByComparingTo("240.00");
        assertThat(again.getLongPickupFee()).isEqualByComparingTo("40.00");
    }

    @Test
    void newDriverAfterADecline_replacesThePreviousFee() {
        searching("240.00", "40.00");

        RideRequestEntity ride = service.assignDriver(RIDE_ID, "drv-2", new BigDecimal("15.50"));

        assertThat(ride.getEstimatedFare()).isEqualByComparingTo("215.50");
        assertThat(ride.getLongPickupFee()).isEqualByComparingTo("15.50");
    }

    @Test
    void newDriverWithoutAFee_removesThePreviousFee() {
        searching("240.00", "40.00");

        RideRequestEntity ride = service.assignDriver(RIDE_ID, "drv-2");

        assertThat(ride.getEstimatedFare()).isEqualByComparingTo("200.00");
        assertThat(ride.getLongPickupFee()).isNull();
        verify(logger).log(anyString(), eq("driver_assigned"), any(), any(), eq("drv-2"), eq("SYSTEM"),
                eq(Map.of("driverId", "drv-2")));
    }

    @Test
    void zeroFee_isNotStored() {
        searching("200.00", null);

        RideRequestEntity ride = service.assignDriver(RIDE_ID, "drv-1", BigDecimal.ZERO);

        assertThat(ride.getEstimatedFare()).isEqualByComparingTo("200.00");
        assertThat(ride.getLongPickupFee()).isNull();
    }

    @Test
    void rideWithoutAnEstimate_keepsNoFee() {
        searching(null, null);

        RideRequestEntity ride = service.assignDriver(RIDE_ID, "drv-1", new BigDecimal("40"));

        assertThat(ride.getEstimatedFare()).isNull();
        assertThat(ride.getLongPickupFee()).isNull();
    }
}
