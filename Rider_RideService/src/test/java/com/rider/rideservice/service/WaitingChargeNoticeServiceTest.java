package com.rider.rideservice.service;

import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.websocket.RideEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.List;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** WAITING_CHARGE_STARTED: once, when the free minutes are over, only for rides with a waiting rate. */
class WaitingChargeNoticeServiceTest {

    private TripTestFixture f;
    private WaitingChargeNoticeService service;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        service = new WaitingChargeNoticeService(f.repo, f.rideService, f.publisher, f.clock,
                mock(PlatformTransactionManager.class));
    }

    private RideRequestEntity waiting(long arrivedSecondsAgo, String rate) {
        RideRequestEntity ride = f.ride(RideStatus.DRIVER_AT_PICKUP);
        ride.setArrivedAtPickupAt(NOW.minusSeconds(arrivedSecondsAgo));
        ride.setFreeWaitingMinutes(3);
        ride.setWaitingChargePerMin(rate == null ? null : new BigDecimal(rate));
        when(f.repo.findWaitingForChargeNotice(anyInt())).thenReturn(List.of(ride));
        return ride;
    }

    @Test
    void afterTheFreeMinutesTheCustomerIsToldOnceWithTheRate() {
        waiting(180, "2.0000");
        when(f.repo.claimWaitingChargeNotice(eq(RIDE_ID), eq(NOW))).thenReturn(1).thenReturn(0);

        assertThat(service.notifyDue()).isEqualTo(1);
        assertThat(service.notifyDue()).as("a second run finds it claimed").isZero();

        ArgumentCaptor<NotificationRequest> push = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms).notify(push.capture());
        assertThat(push.getValue().getEvent()).isEqualTo("WAITING_CHARGE_STARTED");
        assertThat(push.getValue().getVariables()).containsEntry("rideId", RIDE_ID).containsEntry("waitingChargePerMin", "2.0000");
        assertThat(push.getValue().getChannels()).containsExactly("FCM_PUSH", "IN_APP");
        verify(f.publisher).publish(RideEventMessage.builder().event("WAITING_CHARGE_STARTED").rideId(RIDE_ID)
                .status("DRIVER_AT_PICKUP").waitingChargePerMin(new BigDecimal("2.0000")).build());
    }

    @Test
    void beforeTheFreeMinutesAreOverNothingIsClaimed() {
        waiting(179, "2");

        assertThat(service.notifyDue()).isZero();
        verify(f.repo, never()).claimWaitingChargeNotice(anyString(), any());
    }

    @Test
    void aRideWithoutAWaitingRateIsMarkedButNotAnnounced() {
        waiting(600, "0");
        when(f.repo.claimWaitingChargeNotice(eq(RIDE_ID), any())).thenReturn(1);

        assertThat(service.notifyDue()).isZero();
        verify(f.repo).claimWaitingChargeNotice(eq(RIDE_ID), any());
        verify(f.nms, never()).notify(any());
    }

    @Test
    void aFailingRideIsLoggedAndTheSweepGoesOn() {
        waiting(600, "1");
        when(f.repo.claimWaitingChargeNotice(eq(RIDE_ID), any())).thenThrow(new IllegalStateException("db"));

        assertThat(service.notifyDue()).isZero();
    }

    @Test
    void isDueNeedsAnArrival() {
        assertThat(WaitingChargeNoticeService.isDue(RideRequestEntity.builder().build(), NOW)).isFalse();
        assertThat(WaitingChargeNoticeService.isDue(RideRequestEntity.builder().arrivedAtPickupAt(NOW).build(), NOW))
                .as("no free minutes stored: due at once").isTrue();
    }

    @Test
    void theSchedulerRunsTheSweep() {
        WaitingChargeNoticeService sweep = mock(WaitingChargeNoticeService.class);
        new WaitingChargeScheduler(sweep).run();
        verify(sweep).notifyDue();
    }
}
