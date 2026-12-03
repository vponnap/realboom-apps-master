package com.rider.rideservice.service;

import com.rider.rideservice.activeride.ActiveRideLookupService;
import com.rider.rideservice.activeride.RideAccessSnapshot;
import com.rider.rideservice.client.dto.DriverSummary;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.websocket.RideEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.util.List;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** DRIVER_NEARBY: inside the radius, on the way, once per ride, also under concurrent pings. */
class DriverNearbyServiceTest {

    private TripTestFixture f;
    private ActiveRideLookupService lookup;
    private DriverNearbyService service;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        lookup = mock(ActiveRideLookupService.class);
        service = new DriverNearbyService(f.repo, f.rideService, f.settings, f.publisher, lookup, f.clock,
                mock(PlatformTransactionManager.class));
        f.ride(RideStatus.DRIVER_ARRIVING);
    }

    private static RideAccessSnapshot snapshot(RideStatus status, boolean notified) {
        return new RideAccessSnapshot(RIDE_ID, status, CUSTOMER_ID, DRIVER_ID, TENANT, PICKUP_LAT, PICKUP_LNG, CITY,
                notified);
    }

    @Test
    void theFirstPingInsideTheRadiusSendsTheFrameAndThePushWithTheContractVariables() {
        when(f.repo.claimDriverNearbyNotice(eq(RIDE_ID), any())).thenReturn(1);
        DriverSummary driver = new DriverSummary(DRIVER_ID, "Ravi", null, "CAB_ECONOMY", "KA01AB1234", null, null, null);
        com.rider.rideservice.client.DispatchServiceClient dispatch = dispatchOf(driver);

        boolean sent = service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, false), PICKUP_LAT + 0.0045, PICKUP_LNG);

        assertThat(sent).isTrue();
        ArgumentCaptor<RideEventMessage> frame = ArgumentCaptor.forClass(RideEventMessage.class);
        verify(f.publisher).publish(frame.capture());
        assertThat(frame.getValue().getEvent()).isEqualTo("DRIVER_NEARBY");
        assertThat(frame.getValue().getStatus()).isEqualTo("DRIVER_ARRIVING");
        assertThat(frame.getValue().getDistanceMeters()).isBetween(495, 505);
        assertThat(frame.getValue().getDriverName()).isEqualTo("Ravi");
        assertThat(frame.getValue().getVehicleNumber()).isEqualTo("KA01AB1234");
        ArgumentCaptor<NotificationRequest> push = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms).notify(push.capture());
        assertThat(push.getValue().getEvent()).isEqualTo("DRIVER_NEARBY");
        assertThat(push.getValue().getChannels()).containsExactly("FCM_PUSH", "IN_APP");
        assertThat(push.getValue().getEntityType()).isEqualTo("RIDE");
        assertThat(push.getValue().getEntityId()).isEqualTo(RIDE_ID);
        assertThat(push.getValue().getVariables()).containsEntry("rideId", RIDE_ID).containsEntry("driverName", "Ravi")
                .containsEntry("vehicleNumber", "KA01AB1234").containsKey("distanceMeters");
        verify(lookup).evict(RIDE_ID, List.of(DRIVER_ID));
        verify(dispatch).getDriverSummary(DRIVER_ID);
    }

    private com.rider.rideservice.client.DispatchServiceClient dispatchOf(DriverSummary driver) {
        when(f.dispatch.getDriverSummary(anyString())).thenReturn(java.util.Optional.ofNullable(driver));
        return f.dispatch;
    }

    @Test
    void anUnknownDriverStillAlertsWithEmptyNames() {
        when(f.repo.claimDriverNearbyNotice(eq(RIDE_ID), any())).thenReturn(1);
        dispatchOf(null);

        assertThat(service.onDriverPing(snapshot(RideStatus.DRIVER_ACCEPTED, false), PICKUP_LAT, PICKUP_LNG)).isTrue();

        ArgumentCaptor<NotificationRequest> push = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms).notify(push.capture());
        assertThat(push.getValue().getVariables()).containsEntry("driverName", "").containsEntry("vehicleNumber", "")
                .containsEntry("distanceMeters", "0");
    }

    @Test
    void outsideTheRadiusOrNotOnTheWayOrAlreadyToldSendsNothingAndClaimsNothing() {
        assertThat(service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, false), PICKUP_LAT + 0.02, PICKUP_LNG)).isFalse();
        assertThat(service.onDriverPing(snapshot(RideStatus.RIDE_STARTED, false), PICKUP_LAT, PICKUP_LNG)).isFalse();
        assertThat(service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, true), PICKUP_LAT, PICKUP_LNG)).isFalse();

        verify(f.repo, never()).claimDriverNearbyNotice(anyString(), any());
        verify(f.nms, never()).notify(any());
    }

    @Test
    void theCitysRadiusIsUsed() {
        doReturn(300).when(f.settings).driverNearbyRadiusMeters(CITY, TENANT);

        assertThat(service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, false), PICKUP_LAT + 0.0045, PICKUP_LNG))
                .isFalse();
        verify(f.repo, never()).claimDriverNearbyNotice(anyString(), any());
    }

    @Test
    void aLostClaimSendsNothing() {
        when(f.repo.claimDriverNearbyNotice(eq(RIDE_ID), any())).thenReturn(0);

        assertThat(service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, false), PICKUP_LAT, PICKUP_LNG)).isFalse();

        verify(f.nms, never()).notify(any());
        verify(lookup, never()).evict(anyString(), any());
    }

    @Test
    void concurrentPingsInsideTheRadiusAlertExactlyOnce() throws Exception {
        AtomicBoolean claimed = new AtomicBoolean();
        when(f.repo.claimDriverNearbyNotice(eq(RIDE_ID), any()))
                .thenAnswer(inv -> claimed.compareAndSet(false, true) ? 1 : 0);
        int pings = 8;
        ExecutorService pool = Executors.newFixedThreadPool(pings);
        CountDownLatch start = new CountDownLatch(1);
        try {
            List<Future<Boolean>> results = new java.util.ArrayList<>();
            for (int i = 0; i < pings; i++) {
                results.add(pool.submit(() -> {
                    start.await();
                    return service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, false), PICKUP_LAT, PICKUP_LNG);
                }));
            }
            start.countDown();
            long sent = 0;
            for (Future<Boolean> result : results) {
                if (result.get(10, TimeUnit.SECONDS)) {
                    sent++;
                }
            }
            assertThat(sent).isEqualTo(1);
        } finally {
            pool.shutdownNow();
        }
        verify(f.nms, times(1)).notify(any());
        verify(f.repo, times(pings)).claimDriverNearbyNotice(eq(RIDE_ID), any());
    }

    @Test
    void aFailureNeverEscapesToTheRelay() {
        when(f.repo.claimDriverNearbyNotice(eq(RIDE_ID), any())).thenThrow(new IllegalStateException("db down"));

        assertThat(service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, false), PICKUP_LAT, PICKUP_LNG)).isFalse();
    }

    @Test
    void aRideGoneMissingAfterTheClaimSendsNothing() {
        when(f.repo.claimDriverNearbyNotice(eq(RIDE_ID), any())).thenReturn(1);
        f.store.clear();

        assertThat(service.onDriverPing(snapshot(RideStatus.DRIVER_ARRIVING, false), PICKUP_LAT, PICKUP_LNG)).isFalse();
        verify(f.nms, never()).notify(any());
    }
}
