package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.websocket.RideEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.verify;

/**
 * Waiting charge on arrival and start (F2) and the payment-state pushes (B4), through the real RideService.
 */
class RideServiceWaitingAndPaymentPushTest {

    private TripTestFixture f;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
    }

    private List<NotificationRequest> notifications() {
        ArgumentCaptor<NotificationRequest> sent = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms, atLeastOnce()).notify(sent.capture());
        return sent.getAllValues();
    }

    private NotificationRequest notification(String event) {
        return notifications().stream().filter(n -> event.equals(n.getEvent())).findFirst().orElseThrow();
    }

    private List<RideEventMessage> frames() {
        ArgumentCaptor<RideEventMessage> sent = ArgumentCaptor.forClass(RideEventMessage.class);
        verify(f.publisher, atLeastOnce()).publish(sent.capture());
        return sent.getAllValues();
    }

    private RideEventMessage frame(String event) {
        return frames().stream().filter(m -> event.equals(m.getEvent())).findFirst().orElseThrow();
    }

    @Test
    void arrivalStartsTheWaitingTimer_andTheFrameAndPushCarryIt() {
        f.ride(RideStatus.DRIVER_ARRIVING);
        doReturn(5).when(f.settings).waitingFreeMinutes(CITY, TENANT);

        RideRequestEntity out = f.rideService.driverArrivedAtPickup(RIDE_ID, null, null, new BigDecimal("2.5"));

        assertThat(out.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        assertThat(out.getArrivedAtPickupAt()).isEqualTo(NOW);
        assertThat(out.getFreeWaitingMinutes()).isEqualTo(5);
        assertThat(out.getWaitingChargePerMin()).isEqualTo(new BigDecimal("2.5000"));
        RideEventMessage arrived = frame("DRIVER_ARRIVED");
        assertThat(arrived.getStatus()).isEqualTo("DRIVER_AT_PICKUP");
        assertThat(arrived.getArrivedAtPickupAt()).isEqualTo(NOW);
        assertThat(arrived.getFreeWaitingMinutes()).isEqualTo(5);
        assertThat(arrived.getWaitingChargePerMin()).isEqualByComparingTo("2.5");
        assertThat(notification("DRIVER_ARRIVED").getVariables()).containsAllEntriesOf(Map.of(
                "rideId", RIDE_ID, "arrivedAtPickupAt", NOW.toString(), "freeWaitingMinutes", "5",
                "waitingChargePerMin", "2.5000"));
    }

    @Test
    void anArrivalWithoutARateWaitsForFree() {
        f.ride(RideStatus.DRIVER_ARRIVING);

        RideRequestEntity out = f.rideService.driverArrivedAtPickup(RIDE_ID);

        assertThat(out.getWaitingChargePerMin()).isEqualByComparingTo("0");
        assertThat(out.getFreeWaitingMinutes()).isEqualTo(3);
    }

    @Test
    void startChargesStartedMinutesBeyondTheFreeOnes_foldsThemIntoTheFare_andAnnouncesThem() {
        f.ride(RideStatus.DRIVER_ARRIVING);
        f.rideService.driverArrivedAtPickup(RIDE_ID, null, null, new BigDecimal("2"));
        f.clock.set(NOW.plusSeconds(5 * 60 + 30)); // 6 started minutes, 3 free -> 3 charged

        RideRequestEntity started = f.rideService.startRide(RIDE_ID, "1234");

        assertThat(started.getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        assertThat(started.getWaitingMinutes()).isEqualTo(3);
        assertThat(started.getWaitingCharge()).isEqualByComparingTo("6.00");
        assertThat(started.getEstimatedFare()).isEqualByComparingTo("186.00");
        RideEventMessage frame = frame("RIDE_STARTED");
        assertThat(frame.getWaitingMinutes()).isEqualTo(3);
        assertThat(frame.getWaitingCharge()).isEqualTo(new Money("INR", new BigDecimal("6.00")));
        assertThat(notification("RIDE_STARTED").getVariables())
                .containsEntry("waitingMinutes", "3").containsEntry("waitingCharge", "6.00");
    }

    @Test
    void aRetriedStartIsRefusedAndNeverAddsTheChargeTwice() {
        f.ride(RideStatus.DRIVER_ARRIVING);
        f.rideService.driverArrivedAtPickup(RIDE_ID, null, null, new BigDecimal("2"));
        f.clock.set(NOW.plusSeconds(600));
        f.rideService.startRide(RIDE_ID, "1234");
        BigDecimal fareAfterStart = f.current().getEstimatedFare();

        Throwable retry = catchThrowable(() -> f.rideService.startRide(RIDE_ID, "1234"));

        assertThat(retry).isNotNull();
        assertThat(f.current().getEstimatedFare()).isEqualByComparingTo(fareAfterStart);
        assertThat(f.current().getWaitingMinutes()).isEqualTo(7);
    }

    @Test
    void aStartCatchingUpAMissedArrivalChargesNoWaiting() {
        f.ride(RideStatus.DRIVER_ACCEPTED);

        RideRequestEntity started = f.rideService.startRide(RIDE_ID, "1234");

        assertThat(started.getWaitingMinutes()).isZero();
        assertThat(started.getWaitingCharge()).isEqualByComparingTo("0.00");
        assertThat(started.getEstimatedFare()).isEqualByComparingTo("180.00");
    }

    @Test
    void paymentPendingIsPushedWithTheFareTheMethodAndTheWaitingCharge() {
        RideRequestEntity ride = f.ride(RideStatus.RIDE_STARTED);
        ride.setWaitingCharge(new BigDecimal("6.00"));

        f.rideService.completeRide(RIDE_ID, new BigDecimal("186.00"));

        NotificationRequest pending = notification("PAYMENT_PENDING");
        assertThat(pending.getVariables()).containsEntry("rideId", RIDE_ID).containsEntry("finalFare", "186.00")
                .containsEntry("paymentMethod", "CASH").containsEntry("waitingCharge", "6.00");
        assertThat(pending.getChannels()).containsExactly("FCM_PUSH", "IN_APP");
        assertThat(pending.getEntityType()).isEqualTo("RIDE");
        RideEventMessage frame = frame("PAYMENT_PENDING");
        assertThat(frame.getFinalFare().value()).isEqualByComparingTo("186.00");
        assertThat(frame.getPaymentMethod()).isEqualTo("CASH");
        assertThat(frame.getStatus()).isEqualTo("PAYMENT_PENDING");
    }

    @Test
    void cashConfirmationPushesPaymentCompletedAndRideClosed_andFramesCarryFareAndMethod() {
        f.ride(RideStatus.RIDE_STARTED);
        f.rideService.completeRide(RIDE_ID, new BigDecimal("180.00"));

        f.rideService.confirmCash(RIDE_ID, new AuthPrincipal(DRIVER_ID, "DRIVER", TENANT));

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.CLOSED);
        assertThat(notification("PAYMENT_COMPLETED").getVariables()).containsEntry("finalFare", "180.00")
                .containsEntry("paymentMethod", "CASH").containsEntry("rideId", RIDE_ID);
        assertThat(notification("RIDE_CLOSED").getVariables()).containsEntry("finalFare", "180.00");
        RideEventMessage completed = frame("PAYMENT_COMPLETED");
        assertThat(completed.getFinalFare().value()).isEqualByComparingTo("180.00");
        assertThat(completed.getPaymentMethod()).isEqualTo("CASH");
        assertThat(completed.getPaymentStatus()).isEqualTo("COMPLETED");
        assertThat(completed.getCollectedVia()).isEqualTo("CASH");
        assertThat(frame("RIDE_CLOSED").getStatus()).isEqualTo("CLOSED");
    }

    @Test
    void upiCollectionIsCarriedOnThePaymentCompletedPush() {
        f.ride(RideStatus.RIDE_STARTED);
        f.rideService.completeRide(RIDE_ID, new BigDecimal("180.00"));

        f.rideService.confirmCash(RIDE_ID, new AuthPrincipal(DRIVER_ID, "DRIVER", TENANT),
                com.rider.rideservice.model.CashCollectionChannel.UPI);

        assertThat(notification("PAYMENT_COMPLETED").getVariables()).containsEntry("collectedVia", "UPI")
                .containsEntry("paymentMethod", "CASH");
        assertThat(notification("RIDE_CLOSED").getVariables()).doesNotContainKey("collectedVia");
        assertThat(frame("PAYMENT_COMPLETED").getCollectedVia()).isEqualTo("UPI");
    }

    @Test
    void aRepeatedPaymentResultSendsNoSecondPush() {
        f.ride(RideStatus.RIDE_STARTED);
        f.rideService.completeRide(RIDE_ID, new BigDecimal("180.00"));
        AuthPrincipal driver = new AuthPrincipal(DRIVER_ID, "DRIVER", TENANT);
        f.rideService.confirmCash(RIDE_ID, driver);
        f.rideService.confirmCash(RIDE_ID, driver);

        long completedPushes = notifications().stream().filter(n -> "PAYMENT_COMPLETED".equals(n.getEvent())).count();
        assertThat(completedPushes).isEqualTo(1);
    }

    @Test
    void anNmsFailureNeverFailsTheTransition() {
        f.ride(RideStatus.DRIVER_ARRIVING);
        org.mockito.Mockito.doThrow(new IllegalStateException("outbox down")).when(f.nms)
                .notify(org.mockito.ArgumentMatchers.any());

        RideRequestEntity out = f.rideService.driverArrivedAtPickup(RIDE_ID, null, null, BigDecimal.ONE);

        assertThat(out.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        verify(f.repo, atLeastOnce()).findById(anyString());
    }
}
