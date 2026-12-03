package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.EarlyDropTimeoutAction;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.trip.TripConstants;
import com.rider.rideservice.trip.dto.EarlyDropRequest;
import com.rider.rideservice.websocket.RideEventMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.http.HttpStatus;
import org.springframework.transaction.PlatformTransactionManager;

import java.math.BigDecimal;
import java.util.List;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.atLeastOnce;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Early drop end to end (contract section 7.3): request, accept / decline, second answer, timeout sweep. */
class EarlyDropServiceTest {

    private TripTestFixture f;
    private EarlyDropService service;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        service = new EarlyDropService(f.rideService, f.repo, f.stateMachine, f.lock, f.logger, f.publisher, f.nms,
                f.settings, f.positionResolver, f.clock, mock(PlatformTransactionManager.class), f.fareResolver);
    }

    private static EarlyDropRequest requestAt(double lat, double lng) {
        return new EarlyDropRequest(lat, lng, 5.0, NOW.toString(), null, null, "rider feels unwell");
    }

    private static void assertRule(Throwable t, HttpStatus status, String code) {
        assertThat(t).isInstanceOf(RideRuleException.class);
        assertThat(((RideRuleException) t).getStatus()).isEqualTo(status);
        assertThat(((RideRuleException) t).getErrorCode()).isEqualTo(code);
    }

    private RideRequestEntity requested() {
        f.ride(RideStatus.RIDE_STARTED);
        return service.request(RIDE_ID, DRIVER, requestAt(PICKUP_LAT, PICKUP_LNG));
    }

    private List<NotificationRequest> notifications() {
        ArgumentCaptor<NotificationRequest> sent = ArgumentCaptor.forClass(NotificationRequest.class);
        verify(f.nms, atLeastOnce()).notify(sent.capture());
        return sent.getAllValues();
    }

    // ── request ──────────────────────────────────────────────────────────────

    @Test
    void request_movesToEarlyDropRequested_withTimesAndThePoint_publishesAndPushesToTheRider() {
        f.earlyDropRules(90, EarlyDropTimeoutAction.ACCEPT);

        RideRequestEntity out = requested();

        assertThat(out.getStatus()).isEqualTo(RideStatus.EARLY_DROP_REQUESTED);
        assertThat(out.getEarlyDropRequestedAt()).isEqualTo(NOW);
        assertThat(out.getEarlyDropExpiresAt()).isEqualTo(NOW.plusSeconds(90));
        assertThat(out.getActualDropLat()).isEqualTo(PICKUP_LAT);
        assertThat(out.getCompletionDistanceMeters()).isBetween(3300, 3350);
        verify(f.publisher).publish(RideEventMessage.builder().event(TripConstants.WS_EARLY_DROP_REQUESTED)
                .rideId(RIDE_ID).status("EARLY_DROP_REQUESTED").earlyDropExpiresAt(NOW.plusSeconds(90))
                .dropLat(PICKUP_LAT).dropLng(PICKUP_LNG).finalFare(Money.of(new BigDecimal("180.00"), "INR")).build());
        NotificationRequest push = notifications().get(0);
        assertThat(push.getEventCode()).isEqualTo(TripConstants.NMS_EARLY_DROP_REQUESTED);
        assertThat(push.getUserIds()).containsExactly(CUSTOMER_ID);
        assertThat(push.getSourceService()).isEqualTo("rider-ride");
        assertThat(push.getEntityType()).isEqualTo("RIDE");
        assertThat(push.getEntityId()).isEqualTo(RIDE_ID);
        assertThat(push.getTriggeringUserId()).isEqualTo(DRIVER_ID);
        verify(f.logger).log(eq(RIDE_ID), eq(TripConstants.EVENT_EARLY_DROP_REQUESTED), eq(RideStatus.RIDE_STARTED),
                eq(RideStatus.EARLY_DROP_REQUESTED), eq(DRIVER_ID), eq("DRIVER"),
                org.mockito.ArgumentMatchers.argThat(m -> "rider feels unwell".equals(m.get(TripConstants.META_REASON))
                        && m.containsKey(TripConstants.META_EXPIRES_AT)), eq(DRIVER_ID));
    }

    @Test
    void request_onlyByTheAssignedDriver_andOnlyDuringTheTrip() {
        f.ride(RideStatus.RIDE_STARTED);
        assertRule(catchThrowable(() -> service.request(RIDE_ID, OTHER_DRIVER, null)),
                HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_ASSIGNED_DRIVER);
        assertRule(catchThrowable(() -> service.request(RIDE_ID, CUSTOMER, null)),
                HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_ASSIGNED_DRIVER);
        f.ride(RideStatus.DRIVER_AT_PICKUP);
        assertRule(catchThrowable(() -> service.request(RIDE_ID, DRIVER, null)),
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_INVALID_STATE);
        verify(f.repo, never()).save(any());
    }

    @Test
    void request_withoutAnyPosition_stillAsksTheRider_withoutAPoint() {
        f.ride(RideStatus.RIDE_STARTED);

        RideRequestEntity out = service.request(RIDE_ID, DRIVER, null);

        assertThat(out.getStatus()).isEqualTo(RideStatus.EARLY_DROP_REQUESTED);
        assertThat(out.getActualDropLat()).isNull();
        assertThat(out.getCompletionDistanceMeters()).isNull();
    }

    // ── accept / decline ─────────────────────────────────────────────────────

    @Test
    void accept_completesExactlyAsANormalCompletion_atTheOriginalEstimate() {
        requested();

        RideRequestEntity out = service.accept(RIDE_ID, CUSTOMER);

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(out.getFinalFare()).isEqualByComparingTo("180.00");
        InOrder order = inOrder(f.publisher);
        order.verify(f.publisher).publish(RideEventMessage.builder().event(TripConstants.WS_EARLY_DROP_ACCEPTED)
                .rideId(RIDE_ID).status("RIDE_COMPLETED").finalFare(Money.of(new BigDecimal("180.00"), "INR")).build());
        order.verify(f.publisher).publish(RIDE_ID, "RIDE_COMPLETED", "RIDE_COMPLETED", null, Money.of(new BigDecimal("180.00"), "INR"));
        order.verify(f.publisher).publish(RideEventMessage.builder().event("PAYMENT_PENDING").rideId(RIDE_ID)
                .status("PAYMENT_PENDING").finalFare(Money.of(new BigDecimal("180.00"), "INR")).paymentMethod("CASH").build());
        verify(f.tripHistory).save(any());
        verify(f.logger).log(eq(RIDE_ID), eq(TripConstants.EVENT_EARLY_DROP_ACCEPTED), eq(RideStatus.EARLY_DROP_REQUESTED),
                eq(RideStatus.RIDE_COMPLETED), eq(CUSTOMER_ID), eq("USER"), any(), eq(DRIVER_ID));
        assertThat(notifications()).anySatisfy(n -> {
            assertThat(n.getEventCode()).isEqualTo(TripConstants.NMS_EARLY_DROP_ACCEPTED);
            assertThat(n.getUserIds()).containsExactly(DRIVER_ID);
        });
    }

    @Test
    void decline_returnsToTheTrip_andClearsTheRequest() {
        requested();

        RideRequestEntity out = service.decline(RIDE_ID, CUSTOMER);

        assertThat(out.getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        assertThat(out.getEarlyDropExpiresAt()).isNull();
        assertThat(out.getEarlyDropRequestedAt()).isNull();
        assertThat(out.getActualDropLat()).isNull();
        verify(f.publisher).publish(RideEventMessage.builder().event(TripConstants.WS_EARLY_DROP_DECLINED)
                .rideId(RIDE_ID).status("RIDE_STARTED").build());
        assertThat(notifications()).anySatisfy(n -> {
            assertThat(n.getEventCode()).isEqualTo(TripConstants.NMS_EARLY_DROP_DECLINED);
            assertThat(n.getUserIds()).containsExactly(DRIVER_ID);
        });
    }

    @Test
    void aSecondAnswerAfterTheDecision_is409InvalidState() {
        requested();
        service.decline(RIDE_ID, CUSTOMER);

        assertRule(catchThrowable(() -> service.accept(RIDE_ID, CUSTOMER)), HttpStatus.CONFLICT,
                RideErrorCodes.RIDE_INVALID_STATE);
        assertRule(catchThrowable(() -> service.decline(RIDE_ID, CUSTOMER)), HttpStatus.CONFLICT,
                RideErrorCodes.RIDE_INVALID_STATE);

        // and after an acceptance
        service.request(RIDE_ID, DRIVER, null);
        service.accept(RIDE_ID, CUSTOMER);
        assertRule(catchThrowable(() -> service.accept(RIDE_ID, CUSTOMER)), HttpStatus.CONFLICT,
                RideErrorCodes.RIDE_INVALID_STATE);
    }

    @Test
    void onlyTheRidesRider_mayAnswer() {
        requested();

        assertRule(catchThrowable(() -> service.accept(RIDE_ID, OTHER_CUSTOMER)), HttpStatus.FORBIDDEN,
                RideErrorCodes.RIDE_NOT_RIDE_CUSTOMER);
        assertRule(catchThrowable(() -> service.decline(RIDE_ID, DRIVER)), HttpStatus.FORBIDDEN,
                RideErrorCodes.RIDE_NOT_RIDE_CUSTOMER);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.EARLY_DROP_REQUESTED);
    }

    @Test
    void anAnswerRacingAnotherDecision_underTheLock_is409() {
        requested();
        RideRequestEntity raced = f.current();
        // the pre-check sees EARLY_DROP_REQUESTED, but another instance decides before this one takes the lock
        when(f.lock.withLock(eq(RIDE_ID), any())).thenAnswer(inv -> {
            raced.setStatus(RideStatus.RIDE_STARTED);
            return ((java.util.function.Supplier<?>) inv.getArgument(1)).get();
        });

        assertRule(catchThrowable(() -> service.accept(RIDE_ID, CUSTOMER)), HttpStatus.CONFLICT,
                RideErrorCodes.RIDE_INVALID_STATE);
    }

    // ── timeout sweep ────────────────────────────────────────────────────────

    @Test
    void sweep_acceptAction_completesTheRide_asAutoAccepted() {
        RideRequestEntity ride = requested();
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(ride));
        f.clock.set(NOW.plusSeconds(61));

        assertThat(service.applyTimeouts()).isEqualTo(1);

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(f.current().getFinalFare()).isEqualByComparingTo("180.00");
        verify(f.publisher).publish(RideEventMessage.builder().event(TripConstants.WS_EARLY_DROP_AUTO_ACCEPTED)
                .rideId(RIDE_ID).status("RIDE_COMPLETED").finalFare(Money.of(new BigDecimal("180.00"), "INR")).build());
        verify(f.logger).log(eq(RIDE_ID), eq(TripConstants.EVENT_EARLY_DROP_AUTO_ACCEPTED), any(), any(),
                eq("SYSTEM"), eq("SYSTEM"), any(), eq(DRIVER_ID));
    }

    @Test
    void sweep_rejectAction_resumesTheTrip_asAutoDeclined() {
        f.earlyDropRules(60, EarlyDropTimeoutAction.REJECT);
        RideRequestEntity ride = requested();
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(ride));

        assertThat(service.applyTimeouts()).isEqualTo(1);

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        verify(f.publisher).publish(RideEventMessage.builder().event(TripConstants.WS_EARLY_DROP_AUTO_DECLINED)
                .rideId(RIDE_ID).status("RIDE_STARTED").build());
    }

    @Test
    void sweep_isIdempotent_anAlreadyDecidedRideIsSkipped_andOneFailureDoesNotStopTheRest() {
        RideRequestEntity ride = requested();
        service.decline(RIDE_ID, CUSTOMER);
        RideRequestEntity broken = RideRequestEntity.builder().id("broken").status(RideStatus.EARLY_DROP_REQUESTED)
                .tenantId(TENANT).cityCode(CITY).build();
        // "broken" is listed but cannot be loaded (deleted meanwhile); the decided ride is listed by a stale read
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(broken, ride));

        assertThat(service.applyTimeouts()).isZero();

        assertThat(f.current().getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        verify(f.logger, never()).log(eq(RIDE_ID), eq(TripConstants.EVENT_EARLY_DROP_AUTO_ACCEPTED), any(), any(),
                any(), any(), any(), any());
        assertThat(org.slf4j.MDC.get("tenantId")).isNull();
    }

    @Test
    void scheduler_runsTheSweep() {
        EarlyDropService sweep = mock(EarlyDropService.class);
        new EarlyDropTimeoutScheduler(sweep, mock(EarlyDropVoiceCallService.class)).run();
        verify(sweep).applyTimeouts();
    }

    // ── fare: estimate missing (Pricing was down at booking) ─────────────────

    private RideRequestEntity requestedWithoutEstimate() {
        RideRequestEntity ride = requested();
        ride.setEstimatedFare(null);
        ride.setDistanceKm(3.3);
        return ride;
    }

    @Test
    void accept_withoutAnEstimate_requotesBeforeCompleting_andStoresTheQuote() {
        requestedWithoutEstimate();
        when(f.pricing.estimate(any())).thenReturn(PricingEstimateResponse.ofFare("CAB_ECONOMY", 3.3, 0.0,
                new BigDecimal("205.5"), null, null, 1.0, null, null));

        RideRequestEntity out = service.accept(RIDE_ID, CUSTOMER);

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(out.getEstimatedFare()).isEqualByComparingTo("205.50");
        assertThat(out.getFinalFare()).isEqualByComparingTo("205.50");
        verify(f.publisher).publish(RideEventMessage.builder().event(TripConstants.WS_EARLY_DROP_ACCEPTED)
                .rideId(RIDE_ID).status("RIDE_COMPLETED").finalFare(Money.of(new BigDecimal("205.50"), "INR")).build());
    }

    @Test
    void accept_withoutAnEstimate_pricingDown_is409FareUnavailable_andTheRequestStaysOpen() {
        requestedWithoutEstimate();
        when(f.pricing.estimate(any())).thenThrow(new DownstreamUnavailableException("pricing",
                DownstreamUnavailableException.Reason.FAILED, null));

        assertRule(catchThrowable(() -> service.accept(RIDE_ID, CUSTOMER)), HttpStatus.CONFLICT,
                RideErrorCodes.RIDE_FARE_UNAVAILABLE);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.EARLY_DROP_REQUESTED);
        assertThat(f.current().getFinalFare()).isNull();
        // the customer can still decline
        assertThat(service.decline(RIDE_ID, CUSTOMER).getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
    }

    @Test
    void sweep_acceptAction_withoutAFare_leavesTheRequestForTheNextRun() {
        RideRequestEntity ride = requestedWithoutEstimate();
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(ride));
        when(f.pricing.estimate(any())).thenReturn(null);

        assertThat(service.applyTimeouts()).isZero();
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.EARLY_DROP_REQUESTED);

        when(f.pricing.estimate(any())).thenReturn(PricingEstimateResponse.ofFare("CAB_ECONOMY", 3.3, 0.0,
                new BigDecimal("190"), null, null, 1.0, null, null));
        assertThat(service.applyTimeouts()).isEqualTo(1);
        assertThat(f.current().getFinalFare()).isEqualByComparingTo("190.00");
    }

    @Test
    void sweep_aRideDecidedConcurrently_optimisticLockFailure_isSkipped() {
        RideRequestEntity ride = requested();
        when(f.repo.findEarlyDropsDue(any(), anyInt())).thenReturn(List.of(ride));
        when(f.repo.save(any(RideRequestEntity.class))).thenThrow(
                new org.springframework.orm.ObjectOptimisticLockingFailureException(RideRequestEntity.class, RIDE_ID));

        assertThat(service.applyTimeouts()).isZero();
    }
}
