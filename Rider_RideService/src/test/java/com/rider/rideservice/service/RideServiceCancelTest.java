package com.rider.rideservice.service;

import java.math.BigDecimal;
import com.rider.rideservice.client.DispatchServiceClient;
import com.rider.rideservice.client.LocationServiceClient;
import com.rider.rideservice.client.NmsServiceClient;
import com.rider.rideservice.client.PricingServiceClient;
import com.rider.rideservice.config.RideServiceProperties;
import com.rider.rideservice.config.RideSettings;
import com.rider.rideservice.dto.CancelRideRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.events.EventBusPublisher;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.statemachine.RideStateMachine;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** CAB-08: the cancelling actor is recorded and drives the lifecycle event, actor and fee. */
class RideServiceCancelTest {

    private static final String RIDE_ID = "ride-1";

    private RideRequestRepository repository;
    private RideLifecycleLogger lifecycleLogger;
    private RideService rideService;

    @BeforeEach
    void setUp() {
        repository = mock(RideRequestRepository.class);
        lifecycleLogger = mock(RideLifecycleLogger.class);
        RideLockService lock = mock(RideLockService.class);
        when(lock.withLock(eq(RIDE_ID), any()))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        when(repository.save(any(RideRequestEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        rideService = new RideService(repository, mock(TripHistoryRepository.class), new RideStateMachine(),
                lifecycleLogger, lock, mock(RideEventPublisher.class), mock(PricingServiceClient.class),
                mock(DispatchServiceClient.class), mock(LocationServiceClient.class), mock(NmsServiceClient.class),
                new RideSettings(new RideServiceProperties(null, new RideServiceProperties.Cancellation(new BigDecimal("50.00")), null, null, null)),
                mock(EventBusPublisher.class));
    }

    private RideRequestEntity ride(RideStatus status) {
        RideRequestEntity r = RideRequestEntity.builder().id(RIDE_ID).customerId("cust-1").driverId("drv-1")
                .status(status).build();
        when(repository.findById(RIDE_ID)).thenReturn(Optional.of(r));
        return r;
    }

    @Test
    void driverCancel_isRecordedAsDriver_withDriverEventActorAndNoRiderFee() {
        RideRequestEntity r = ride(RideStatus.DRIVER_ARRIVING);

        rideService.cancel(RIDE_ID, new CancelRideRequest("flat tyre", "DRIVER"));

        assertThat(r.getStatus()).isEqualTo(RideStatus.CANCELLED);
        assertThat(r.getCancelledBy()).isEqualTo("DRIVER");
        assertThat(r.getCancellationFee()).isZero();
        verify(lifecycleLogger).log(eq(RIDE_ID), eq("cancelled_by_driver"), eq(RideStatus.DRIVER_ARRIVING),
                eq(RideStatus.CANCELLED), eq("drv-1"), eq("DRIVER"), any(), eq("drv-1"));
    }

    @Test
    @SuppressWarnings("unchecked")
    void riderCancel_fromDriverArriving_keepsTheExistingFeeAndEventName() {
        RideRequestEntity r = ride(RideStatus.DRIVER_ARRIVING);

        rideService.cancel(RIDE_ID, new CancelRideRequest("changed mind", null));

        assertThat(r.getCancelledBy()).isEqualTo("CUSTOMER");
        assertThat(r.getCancellationFee()).isEqualTo(new BigDecimal("50.00"));
        ArgumentCaptor<Map<String, Object>> meta = ArgumentCaptor.forClass(Map.class);
        verify(lifecycleLogger).log(eq(RIDE_ID), eq("cancelled_by_rider"), eq(RideStatus.DRIVER_ARRIVING),
                eq(RideStatus.CANCELLED), eq("cust-1"), eq("USER"), meta.capture(), any());
        assertThat(meta.getValue()).containsEntry("cancelledBy", "CUSTOMER");
    }

    @Test
    void riderCancel_readsTheFeeForTheRideCityAndOrganization() {
        RideSettings settings = mock(RideSettings.class);
        when(settings.cancellation("HYD", "org-a"))
                .thenReturn(new RideServiceProperties.Cancellation(new BigDecimal("30.00")));
        RideLockService lock = mock(RideLockService.class);
        when(lock.withLock(eq(RIDE_ID), any())).thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        RideService cityAware = new RideService(repository, mock(TripHistoryRepository.class), new RideStateMachine(),
                lifecycleLogger, lock, mock(RideEventPublisher.class), mock(PricingServiceClient.class),
                mock(DispatchServiceClient.class), mock(LocationServiceClient.class), mock(NmsServiceClient.class),
                settings, mock(EventBusPublisher.class));
        RideRequestEntity r = ride(RideStatus.DRIVER_ARRIVING);
        r.setCityCode("HYD");
        r.setTenantId("org-a");

        cityAware.cancel(RIDE_ID, new CancelRideRequest("changed mind", null));

        assertThat(r.getCancellationFee()).isEqualByComparingTo("30.00");
    }

    @Test
    void aliasesForTheRiderAreAcceptedCaseInsensitively() {
        for (String alias : new String[]{"rider", "Customer", "USER"}) {
            RideRequestEntity r = ride(RideStatus.SEARCHING);
            rideService.cancel(RIDE_ID, new CancelRideRequest("x", alias));
            assertThat(r.getCancelledBy()).isEqualTo("CUSTOMER");
        }
    }

    @Test
    void systemCancel_isRecordedAsSystem() {
        RideRequestEntity r = ride(RideStatus.SEARCHING);

        rideService.cancel(RIDE_ID, new CancelRideRequest("timeout", "system"));

        assertThat(r.getCancelledBy()).isEqualTo("SYSTEM");
        verify(lifecycleLogger).log(eq(RIDE_ID), eq("cancelled_by_system"), eq(RideStatus.SEARCHING),
                eq(RideStatus.CANCELLED), eq("SYSTEM"), eq("SYSTEM"), any(), any());
    }

    @Test
    void unknownCancelledBy_isRejectedWith400AndTheRideIsUntouched() {
        RideRequestEntity r = ride(RideStatus.SEARCHING);

        assertThatThrownBy(() -> rideService.cancel(RIDE_ID, new CancelRideRequest("x", "alien")))
                .isInstanceOf(BookingException.class).hasMessageContaining("cancelledBy");
        assertThat(r.getStatus()).isEqualTo(RideStatus.SEARCHING);
    }

    @Test
    void cancelAfterTripStarted_isStillRefused() {
        ride(RideStatus.RIDE_STARTED);

        assertThatThrownBy(() -> rideService.cancel(RIDE_ID, new CancelRideRequest("x", "DRIVER")))
                .isInstanceOf(BookingException.class);
    }
}
