package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import com.railcab.resilient.DownstreamUnavailableException;
import com.rider.rideservice.client.dto.DriverPosition;
import com.rider.rideservice.client.dto.PricingEstimateRequest;
import com.rider.rideservice.client.dto.PricingEstimateResponse;
import com.rider.rideservice.client.dto.RouteResponse;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.shared.exception.RideErrorCodes;
import com.rider.rideservice.shared.exception.RideRuleException;
import com.rider.rideservice.trip.LocationOverrideReason;
import com.rider.rideservice.trip.TripConstants;
import com.rider.rideservice.trip.dto.LocationFixRequest;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;

import java.math.BigDecimal;
import java.util.Map;
import java.util.Optional;

import static com.rider.rideservice.service.TripTestFixture.*;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Driver arriving/arrived/start/complete: assigned-driver check, the 7.2 location rules and their lifecycle log. */
class DriverTripServiceTest {

    private TripTestFixture f;
    private DriverTripService service;

    @BeforeEach
    void setUp() {
        f = new TripTestFixture();
        service = new DriverTripService(f.rideService, f.stateMachine, f.positionResolver, f.settings, f.logger,
                f.fareResolver, f.waitingRates, f.disputes);
    }

    private static LocationFixRequest fixAt(double lat, double lng) {
        return new LocationFixRequest(lat, lng, 6.0, NOW.minusSeconds(5).toString(), null, null);
    }

    private static LocationFixRequest noFix(LocationOverrideReason reason) {
        return new LocationFixRequest(null, null, null, null, reason, reason == null ? null : "phone GPS off");
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> metadataOf(String event) {
        ArgumentCaptor<Map<String, Object>> meta = ArgumentCaptor.forClass(Map.class);
        verify(f.logger).log(eq(RIDE_ID), eq(event), any(), any(), anyString(), anyString(), meta.capture(), any());
        return meta.getValue();
    }

    private static void assertRule(Throwable t, HttpStatus status, String code) {
        assertThat(t).isInstanceOf(RideRuleException.class);
        RideRuleException e = (RideRuleException) t;
        assertThat(e.getStatus()).isEqualTo(status);
        assertThat(e.getErrorCode()).isEqualTo(code);
    }

    // ── assigned-driver check on all four steps ───────────────────────────────

    @ParameterizedTest
    @ValueSource(strings = {"arriving", "arrived", "start", "complete"})
    void onlyTheAssignedDriver_mayCallAnyStep(String step) {
        for (AuthPrincipal caller : new AuthPrincipal[]{OTHER_DRIVER, CUSTOMER, null,
                new AuthPrincipal(DRIVER_ID, "CUSTOMER", TENANT)}) {
            f.ride(RideStatus.DRIVER_ACCEPTED);
            Throwable t = org.assertj.core.api.Assertions.catchThrowable(() -> call(step, caller));
            assertRule(t, HttpStatus.FORBIDDEN, RideErrorCodes.RIDE_NOT_ASSIGNED_DRIVER);
        }
        verify(f.repo, never()).save(any());
    }

    private void call(String step, AuthPrincipal caller) {
        switch (step) {
            case "arriving" -> service.driverArriving(RIDE_ID, caller, null);
            case "arrived" -> service.driverArrived(RIDE_ID, caller, null);
            case "start" -> service.startRide(RIDE_ID, "1234", caller, null);
            default -> service.completeRide(RIDE_ID, null, caller, null);
        }
    }

    @Test
    void aStepFromTheWrongStatus_is409InvalidState_beforeAnyLocationLookup() {
        f.ride(RideStatus.RIDE_STARTED);
        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> service.driverArrived(RIDE_ID, DRIVER, null)),
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_INVALID_STATE);
        f.ride(RideStatus.DRIVER_ARRIVING);
        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> service.completeRide(RIDE_ID, null, DRIVER, null)),
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_INVALID_STATE);
        f.ride(RideStatus.RIDE_STARTED);
        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> service.startRide(RIDE_ID, "1234", DRIVER, null)),
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_INVALID_STATE);
        verify(f.location, never()).getDriverPosition(anyString(), any());
    }

    // ── arriving / start: position logged only ────────────────────────────────

    @Test
    void arriving_logsTheDriversPosition_andMovesOn() {
        f.ride(RideStatus.DRIVER_ACCEPTED);

        RideRequestEntity out = service.driverArriving(RIDE_ID, DRIVER, fixAt(PICKUP_LAT + 0.01, PICKUP_LNG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.DRIVER_ARRIVING);
        Map<String, Object> meta = metadataOf("driver_arriving");
        assertThat(meta).containsEntry(TripConstants.META_POSITION_SOURCE, "CLIENT")
                .containsEntry(TripConstants.META_RADIUS_METERS, 500)
                .containsEntry(TripConstants.META_POSITION_AGE_SECONDS, 5L)
                .containsEntry(TripConstants.META_OUTCOME, TripConstants.OUTCOME_PROCEEDED)
                .containsKey(TripConstants.META_OVERRIDE_REASON);
        assertThat((Integer) meta.get(TripConstants.META_DISTANCE_METERS)).isBetween(1100, 1125);
    }

    @Test
    void start_verifiesTheOtp_andLogsThePosition_evenWhenEnforcedAndFar() {
        f.locationRules(true, false);
        f.ride(RideStatus.DRIVER_AT_PICKUP);

        RideRequestEntity out = service.startRide(RIDE_ID, "1234", DRIVER, fixAt(DROP_LAT, DROP_LNG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        assertThat(metadataOf("ride_started")).containsEntry(TripConstants.META_POSITION_SOURCE, "CLIENT");
    }

    // ── arrived: pickup radius ───────────────────────────────────────────────

    @Test
    void arrived_farWhileEnforced_is422NotAtPickup_logsTheRefusal_andDoesNotMove() {
        f.locationRules(true, true);
        f.ride(RideStatus.DRIVER_ARRIVING);

        Throwable t = org.assertj.core.api.Assertions.catchThrowable(
                () -> service.driverArrived(RIDE_ID, DRIVER, fixAt(DROP_LAT, DROP_LNG)));

        assertRule(t, HttpStatus.UNPROCESSABLE_ENTITY, RideErrorCodes.RIDE_NOT_AT_PICKUP);
        assertThat(((RideRuleException) t).getDistanceMeters()).isBetween(3300, 3350);
        assertThat(((RideRuleException) t).getRadiusMeters()).isEqualTo(500);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.DRIVER_ARRIVING);
        verify(f.logger).log(eq(RIDE_ID), eq(TripConstants.EVENT_ARRIVAL_REFUSED), eq(RideStatus.DRIVER_ARRIVING),
                isNull(), eq(DRIVER_ID), eq("DRIVER"), any(), eq(DRIVER_ID));
        assertThat(metadataOf(TripConstants.EVENT_ARRIVAL_REFUSED))
                .containsEntry(TripConstants.META_OUTCOME, TripConstants.OUTCOME_REFUSED)
                .containsEntry(TripConstants.META_ERROR_CODE, RideErrorCodes.RIDE_NOT_AT_PICKUP);
    }

    @Test
    void arrived_farWithEnforcementOff_proceeds_andRecordsTheDistance() {
        f.ride(RideStatus.DRIVER_ARRIVING);

        RideRequestEntity out = service.driverArrived(RIDE_ID, DRIVER, fixAt(DROP_LAT, DROP_LNG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        assertThat(out.getArrivalDistanceMeters()).isBetween(3300, 3350);
        assertThat(metadataOf("driver_at_pickup")).containsEntry(TripConstants.META_ENFORCED, false)
                .containsEntry(TripConstants.META_OUTCOME, TripConstants.OUTCOME_PROCEEDED);
    }

    @Test
    void arrived_usesLocationsPing_whenFresh() {
        f.locationRules(true, true);
        f.ride(RideStatus.DRIVER_ARRIVING);
        when(f.location.getDriverPosition(DRIVER_ID, TENANT)).thenReturn(Optional.of(
                new DriverPosition(DRIVER_ID, PICKUP_LAT, PICKUP_LNG, NOW.minusSeconds(3).toEpochMilli())));

        RideRequestEntity out = service.driverArrived(RIDE_ID, DRIVER, fixAt(DROP_LAT, DROP_LNG));

        assertThat(out.getArrivalDistanceMeters()).isZero();
        assertThat(metadataOf("driver_at_pickup")).containsEntry(TripConstants.META_POSITION_SOURCE, "LOCATION")
                .containsEntry(TripConstants.META_POSITION_AGE_SECONDS, 3L);
    }

    @Test
    void arrived_noPositionEnforced_withReason_proceedsFlaggedAndStoresTheReason() {
        f.locationRules(true, true);
        f.ride(RideStatus.DRIVER_ARRIVING);

        RideRequestEntity out = service.driverArrived(RIDE_ID, DRIVER, noFix(LocationOverrideReason.GPS_UNAVAILABLE));

        assertThat(out.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        assertThat(out.getLocationOverrideReason()).isEqualTo("GPS_UNAVAILABLE");
        assertThat(metadataOf("driver_at_pickup"))
                .containsEntry(TripConstants.META_OUTCOME, TripConstants.OUTCOME_OVERRIDDEN)
                .containsEntry(TripConstants.META_POSITION_SOURCE, "NONE")
                .containsEntry(TripConstants.META_OVERRIDE_REASON, "GPS_UNAVAILABLE")
                .containsEntry(TripConstants.META_OVERRIDE_NOTE, "phone GPS off");
    }

    @Test
    void arrived_noPositionEnforced_withoutReason_is422LocationRequired() {
        f.locationRules(true, true);
        f.ride(RideStatus.DRIVER_ARRIVING);

        assertRule(org.assertj.core.api.Assertions.catchThrowable(
                        () -> service.driverArrived(RIDE_ID, DRIVER, null)),
                HttpStatus.UNPROCESSABLE_ENTITY, RideErrorCodes.RIDE_LOCATION_REQUIRED);
    }

    @Test
    void arrived_noPositionEnforced_overrideNotAllowed_is422OverrideNotAllowed() {
        f.locationRules(true, false);
        f.ride(RideStatus.DRIVER_ARRIVING);

        assertRule(org.assertj.core.api.Assertions.catchThrowable(
                        () -> service.driverArrived(RIDE_ID, DRIVER, noFix(LocationOverrideReason.PICKUP_PIN_WRONG))),
                HttpStatus.UNPROCESSABLE_ENTITY, RideErrorCodes.RIDE_LOCATION_OVERRIDE_NOT_ALLOWED);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.DRIVER_ARRIVING);
    }

    @Test
    void arrived_aStaleFixCountsAsNoPosition() {
        f.locationRules(true, true);
        f.ride(RideStatus.DRIVER_ARRIVING);
        LocationFixRequest stale = new LocationFixRequest(PICKUP_LAT, PICKUP_LNG, 5.0,
                NOW.minusSeconds(600).toString(), null, null);

        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> service.driverArrived(RIDE_ID, DRIVER, stale)),
                HttpStatus.UNPROCESSABLE_ENTITY, RideErrorCodes.RIDE_LOCATION_REQUIRED);
    }

    @Test
    void arrived_locationDown_fallsBackToTheAppsFix() {
        f.locationRules(true, true);
        f.ride(RideStatus.DRIVER_ARRIVING);
        when(f.location.getDriverPosition(DRIVER_ID, TENANT)).thenThrow(new DownstreamUnavailableException(
                "location", DownstreamUnavailableException.Reason.TIMEOUT, null));

        RideRequestEntity out = service.driverArrived(RIDE_ID, DRIVER, fixAt(PICKUP_LAT, PICKUP_LNG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.DRIVER_AT_PICKUP);
        assertThat(metadataOf("driver_at_pickup")).containsEntry(TripConstants.META_POSITION_SOURCE, "CLIENT");
    }

    // ── complete: drop radius, estimate always charged ───────────────────────

    @Test
    void complete_farWhileEnforced_is409EarlyDropConfirmationRequired_withDistance() {
        f.locationRules(true, true);
        f.ride(RideStatus.RIDE_STARTED);

        Throwable t = org.assertj.core.api.Assertions.catchThrowable(
                () -> service.completeRide(RIDE_ID, null, DRIVER, fixAt(PICKUP_LAT, PICKUP_LNG)));

        assertRule(t, HttpStatus.CONFLICT, RideErrorCodes.EARLY_DROP_CONFIRMATION_REQUIRED);
        assertThat(((RideRuleException) t).getRadiusMeters()).isEqualTo(300);
        assertThat(((RideRuleException) t).getDistanceMeters()).isBetween(3300, 3350);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        verify(f.logger).log(eq(RIDE_ID), eq(TripConstants.EVENT_COMPLETION_REFUSED), eq(RideStatus.RIDE_STARTED),
                isNull(), eq(DRIVER_ID), eq("DRIVER"), any(), eq(DRIVER_ID));
    }

    @Test
    void complete_atTheDrop_chargesTheEstimate_ignoringTheDriversFinalFare() {
        f.locationRules(true, true);
        f.ride(RideStatus.RIDE_STARTED);

        RideRequestEntity out = service.completeRide(RIDE_ID, new BigDecimal("999"), DRIVER, fixAt(DROP_LAT, DROP_LNG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(out.getFinalFare()).isEqualByComparingTo("180.00");
        assertThat(out.getActualDropLat()).isEqualTo(DROP_LAT);
        assertThat(out.getCompletionDistanceMeters()).isZero();
        verify(f.publisher).publish(RIDE_ID, "RIDE_COMPLETED", "RIDE_COMPLETED", null, Money.of(new BigDecimal("180.00"), "INR"));
        Map<String, Object> meta = metadataOf("ride_completed");
        assertThat(meta).containsEntry(TripConstants.META_IGNORED_FINAL_FARE, new BigDecimal("999"))
                .containsEntry("finalFare", new BigDecimal("180.00"));
    }

    @Test
    void complete_noPositionEnforced_withReason_storesTheReason_andNoDropPoint() {
        f.locationRules(true, true);
        f.ride(RideStatus.RIDE_STARTED);

        RideRequestEntity out = service.completeRide(RIDE_ID, null, DRIVER, noFix(LocationOverrideReason.DROP_PIN_WRONG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(out.getLocationOverrideReason()).isEqualTo("DROP_PIN_WRONG");
        assertThat(out.getActualDropLat()).isNull();
        // nobody confirmed the drop point: the ride is completed with a dispute for operations
        assertThat(out.getDisputeStatus()).isEqualTo(com.rider.rideservice.model.DisputeStatus.OPEN);
        assertThat(out.getDisputeReason()).isEqualTo(com.rider.rideservice.model.DisputeReason.COMPLETED_WITH_OVERRIDE);
        assertThat(out.getDisputeOpenedAt()).isEqualTo(NOW);
        org.mockito.ArgumentCaptor<com.rider.rideservice.client.dto.NotificationRequest> sent =
                org.mockito.ArgumentCaptor.forClass(com.rider.rideservice.client.dto.NotificationRequest.class);
        verify(f.nms, org.mockito.Mockito.atLeastOnce()).notify(sent.capture());
        assertThat(sent.getAllValues()).anySatisfy(n -> {
            assertThat(n.getEvent()).isEqualTo("RIDE_DISPUTE_OPENED");
            assertThat(n.getVariables()).containsEntry("reason", "COMPLETED_WITH_OVERRIDE");
        });
    }

    @Test
    void complete_withoutAnOverrideReason_opensNoDispute() {
        f.locationRules(false, true);
        f.ride(RideStatus.RIDE_STARTED);

        RideRequestEntity out = service.completeRide(RIDE_ID, null, DRIVER, null);

        assertThat(out.getDisputeStatus()).isNull();
    }

    @Test
    void arrived_snapshotsTheWaitingRateFromPricing() {
        f.ride(RideStatus.DRIVER_ARRIVING);
        org.mockito.Mockito.when(f.waitingRates.rateFor(org.mockito.ArgumentMatchers.any()))
                .thenReturn(new java.math.BigDecimal("1.7500"));

        RideRequestEntity out = service.driverArrived(RIDE_ID, DRIVER, noFix(null));

        assertThat(out.getWaitingChargePerMin()).isEqualByComparingTo("1.75");
        assertThat(out.getArrivedAtPickupAt()).isEqualTo(NOW);
        assertThat(out.getFreeWaitingMinutes()).isEqualTo(3);
    }

    @Test
    void complete_noPositionEnforced_withoutReason_is422LocationRequired() {
        f.locationRules(true, true);
        f.ride(RideStatus.RIDE_STARTED);

        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> service.completeRide(RIDE_ID, null, DRIVER, null)),
                HttpStatus.UNPROCESSABLE_ENTITY, RideErrorCodes.RIDE_LOCATION_REQUIRED);
    }

    @Test
    void complete_withEnforcementOff_farAway_stillCompletes() {
        f.ride(RideStatus.RIDE_STARTED);

        RideRequestEntity out = service.completeRide(RIDE_ID, null, DRIVER, fixAt(PICKUP_LAT, PICKUP_LNG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(out.getCompletionDistanceMeters()).isBetween(3300, 3350);
    }

    // ── fare: estimate missing (Pricing was down at booking) ─────────────────

    private static PricingEstimateResponse quote(String total) {
        return PricingEstimateResponse.ofFare("CAB_ECONOMY", 3.3, 12.0, new BigDecimal(total), null, null, 1.0, null, null);
    }

    @Test
    void complete_withAnEstimate_chargesIt_andNeverCallsPricing() {
        f.ride(RideStatus.RIDE_STARTED);

        RideRequestEntity out = service.completeRide(RIDE_ID, null, DRIVER, fixAt(DROP_LAT, DROP_LNG));

        assertThat(out.getFinalFare()).isEqualByComparingTo("180.00");
        verify(f.pricing, never()).estimate(any());
        assertThat(metadataOf("ride_completed")).doesNotContainKey(TripConstants.META_FARE_REQUOTED);
    }

    @Test
    void complete_withoutAnEstimate_requotesFromTheRide_andStoresItAsEstimateAndFare() {
        RideRequestEntity ride = f.ride(RideStatus.RIDE_STARTED);
        ride.setEstimatedFare(null);
        ride.setDistanceKm(3.3);
        when(f.pricing.estimate(any())).thenReturn(quote("212.40"));

        RideRequestEntity out = service.completeRide(RIDE_ID, new BigDecimal("1"), DRIVER, fixAt(DROP_LAT, DROP_LNG));

        assertThat(out.getStatus()).isEqualTo(RideStatus.PAYMENT_PENDING);
        assertThat(out.getEstimatedFare()).isEqualByComparingTo("212.40");
        assertThat(out.getFinalFare()).isEqualByComparingTo("212.40");
        ArgumentCaptor<PricingEstimateRequest> sent = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(f.pricing).estimate(sent.capture());
        assertThat(sent.getValue()).isEqualTo(new PricingEstimateRequest(PICKUP_LAT, PICKUP_LNG, DROP_LAT, DROP_LNG,
                3.3, 0.0, "CAB_ECONOMY", null, null, CUSTOMER_ID, CITY));
        // the stored distance is used: no route lookup
        verify(f.location, never()).getRoute(any(), any(), any(), any());
        assertThat(metadataOf("ride_completed")).containsEntry(TripConstants.META_FARE_REQUOTED, true)
                .containsEntry("finalFare", new BigDecimal("212.40"));
        verify(f.publisher).publish(RIDE_ID, "RIDE_COMPLETED", "RIDE_COMPLETED", null, Money.of(new BigDecimal("212.40"), "INR"));
    }

    @Test
    void complete_withoutAnEstimateOrDistance_takesTheRouteFromLocation_likeABooking() {
        f.ride(RideStatus.RIDE_STARTED).setEstimatedFare(null);
        when(f.location.getRoute(PICKUP_LAT, PICKUP_LNG, DROP_LAT, DROP_LNG))
                .thenReturn(Optional.of(new RouteResponse(4.1, 14.0)));
        when(f.pricing.estimate(any())).thenReturn(quote("150"));

        RideRequestEntity out = service.completeRide(RIDE_ID, null, DRIVER, null);

        assertThat(out.getFinalFare()).isEqualByComparingTo("150.00");
        ArgumentCaptor<PricingEstimateRequest> sent = ArgumentCaptor.forClass(PricingEstimateRequest.class);
        verify(f.pricing).estimate(sent.capture());
        assertThat(sent.getValue().distanceKm()).isEqualTo(4.1);
        assertThat(sent.getValue().durationMinutes()).isEqualTo(14.0);
    }

    @Test
    void complete_withoutAnEstimate_locationDownToo_stillQuotesWithoutARoute() {
        f.ride(RideStatus.RIDE_STARTED).setEstimatedFare(null);
        when(f.location.getRoute(any(), any(), any(), any())).thenThrow(new DownstreamUnavailableException("location",
                DownstreamUnavailableException.Reason.TIMEOUT, null));
        when(f.pricing.estimate(any())).thenReturn(quote("99"));

        assertThat(service.completeRide(RIDE_ID, null, DRIVER, null).getFinalFare()).isEqualByComparingTo("99.00");
    }

    @Test
    void complete_withoutAnEstimate_pricingDown_is409FareUnavailable_andTheRideStaysStarted() {
        f.ride(RideStatus.RIDE_STARTED).setEstimatedFare(null);
        when(f.pricing.estimate(any())).thenThrow(new DownstreamUnavailableException("pricing",
                DownstreamUnavailableException.Reason.CIRCUIT_OPEN, null));

        Throwable t = org.assertj.core.api.Assertions.catchThrowable(
                () -> service.completeRide(RIDE_ID, new BigDecimal("500"), DRIVER, fixAt(DROP_LAT, DROP_LNG)));

        assertRule(t, HttpStatus.CONFLICT, RideErrorCodes.RIDE_FARE_UNAVAILABLE);
        assertThat(t).hasMessage(TripConstants.MSG_FARE_UNAVAILABLE);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
        assertThat(f.current().getFinalFare()).isNull();
        verify(f.repo, never()).save(any());
        verify(f.publisher, never()).publish(anyString(), anyString(), anyString(), any(), any());
    }

    @Test
    void complete_withoutAnEstimate_pricingAnswersNoFare_is409FareUnavailable() {
        f.ride(RideStatus.RIDE_STARTED).setEstimatedFare(null);
        when(f.pricing.estimate(any())).thenReturn(null);

        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> service.completeRide(RIDE_ID, null, DRIVER, null)),
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_FARE_UNAVAILABLE);

        when(f.pricing.estimate(any())).thenReturn(quote("-1"));
        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> service.completeRide(RIDE_ID, null, DRIVER, null)),
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_FARE_UNAVAILABLE);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
    }

    @Test
    void finishTrip_neverReachesPaymentPendingWithoutAnAmount() {
        f.ride(RideStatus.RIDE_STARTED).setEstimatedFare(null);

        assertRule(org.assertj.core.api.Assertions.catchThrowable(() -> f.rideService.completeRide(RIDE_ID, null)),
                HttpStatus.CONFLICT, RideErrorCodes.RIDE_FARE_UNAVAILABLE);
        assertThat(f.current().getStatus()).isEqualTo(RideStatus.RIDE_STARTED);
    }
}
