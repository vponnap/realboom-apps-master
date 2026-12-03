package com.rider.rideservice.service;


import com.rider.rideservice.shared.Money;
import java.math.BigDecimal;
import com.rider.rideservice.dto.AdminRideRequests;
import com.rider.rideservice.entity.RideRequestEntity;
import com.rider.rideservice.entity.TripHistoryEntity;
import com.rider.rideservice.model.PaymentStatus;
import com.rider.rideservice.model.RideStatus;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.repository.TripHistoryRepository;
import com.rider.rideservice.shared.exception.BookingException;
import com.rider.rideservice.websocket.RideEventPublisher;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.web.server.ResponseStatusException;

import java.util.Map;
import java.util.Optional;
import java.util.function.Supplier;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Unit tests for the Rider_AdminAPI operator overrides: one success + one rejection per
 * operation, plus the audit-row contract (eventName / actorRole ADMIN / actorId / metadata).
 */
class AdminRideServiceTest {

    private static final String RIDE_ID = "ride-1";
    private static final String ADMIN = "admin-7";

    private RideRequestRepository rideRequestRepository;
    private TripHistoryRepository tripHistoryRepository;
    private RideLifecycleLogger lifecycleLogger;
    private RideLockService rideLockService;
    private RideEventPublisher eventPublisher;
    private RideService rideService;
    private AdminRideService service;

    @BeforeEach
    void setUp() {
        rideRequestRepository = mock(RideRequestRepository.class);
        tripHistoryRepository = mock(TripHistoryRepository.class);
        lifecycleLogger = mock(RideLifecycleLogger.class);
        rideLockService = mock(RideLockService.class);
        eventPublisher = mock(RideEventPublisher.class);
        rideService = mock(RideService.class);

        when(rideLockService.withLock(eq(RIDE_ID), any()))
                .thenAnswer(inv -> ((Supplier<?>) inv.getArgument(1)).get());
        when(rideRequestRepository.save(any(RideRequestEntity.class))).thenAnswer(inv -> inv.getArgument(0));
        when(rideService.generateOtp()).thenReturn("4321");

        service = new AdminRideService(rideRequestRepository, tripHistoryRepository, lifecycleLogger,
                rideLockService, eventPublisher, rideService);
    }

    private RideRequestEntity rideAt(RideStatus status) {
        RideRequestEntity ride = RideRequestEntity.builder()
                .id(RIDE_ID).customerId("cust-1").driverId("drv-old")
                .estimatedFare(new BigDecimal("100.00")).status(status).build();
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.of(ride));
        return ride;
    }

    @SuppressWarnings("unchecked")
    private Map<String, Object> capturedMetadata(String eventName, RideStatus from, RideStatus to) {
        ArgumentCaptor<Map<String, Object>> meta = ArgumentCaptor.forClass(Map.class);
        if (eventName.equals("ADMIN_CANCELLED") || eventName.equals("ADMIN_FORCE_COMPLETED")) {
            // these end the ride, so the event names its driver for Dispatch
            verify(lifecycleLogger).log(eq(RIDE_ID), eq(eventName), eq(from), eq(to), eq(ADMIN), eq("ADMIN"), meta.capture(), eq("drv-old"));
        } else {
            verify(lifecycleLogger).log(eq(RIDE_ID), eq(eventName), eq(from), eq(to), eq(ADMIN), eq("ADMIN"), meta.capture());
        }
        return meta.getValue();
    }

    private static void assertStatus(HttpStatus expected, ResponseStatusException e) {
        assertEquals(expected.value(), e.getStatusCode().value());
    }

    // ── cancel ────────────────────────────────────────────────────────────────

    @Test
    void cancel_setsCancelledByAdminAndAudits() {
        rideAt(RideStatus.DRIVER_ARRIVING);

        RideRequestEntity result = service.cancel(RIDE_ID, new AdminRideRequests.Cancel("fraud", ADMIN));

        assertEquals(RideStatus.CANCELLED, result.getStatus());
        assertEquals("ADMIN", result.getCancelledBy());
        assertEquals("fraud", result.getCancellationReason());
        assertEquals(new BigDecimal("0.00"), result.getCancellationFee());
        assertEquals("fraud", capturedMetadata("ADMIN_CANCELLED", RideStatus.DRIVER_ARRIVING, RideStatus.CANCELLED).get("reason"));
        verify(eventPublisher).publish(RIDE_ID, "RIDE_CANCELLED", "CANCELLED", "fraud", null);
        verify(rideService).notifyRide(eq(result), eq("BOOKING_CANCELLED"), anyMap());
    }

    @Test
    void cancel_terminalRide_conflict() {
        rideAt(RideStatus.CLOSED);
        var e = assertThrows(ResponseStatusException.class,
                () -> service.cancel(RIDE_ID, new AdminRideRequests.Cancel("x", ADMIN)));
        assertStatus(HttpStatus.CONFLICT, e);
        verify(rideRequestRepository, never()).save(any());
    }

    @Test
    void cancel_unknownRide_notFound() {
        when(rideRequestRepository.findById(RIDE_ID)).thenReturn(Optional.empty());
        var e = assertThrows(ResponseStatusException.class,
                () -> service.cancel(RIDE_ID, new AdminRideRequests.Cancel("x", ADMIN)));
        assertStatus(HttpStatus.NOT_FOUND, e);
    }

    @Test
    void lockContention_mapsToConflict() {
        when(rideLockService.withLock(eq(RIDE_ID), any())).thenThrow(new BookingException("busy"));
        var e = assertThrows(ResponseStatusException.class,
                () -> service.cancel(RIDE_ID, new AdminRideRequests.Cancel("x", ADMIN)));
        assertStatus(HttpStatus.CONFLICT, e);
    }

    // ── reassign ──────────────────────────────────────────────────────────────

    @Test
    void reassign_setsDriverRegeneratesOtpAndAudits() {
        RideRequestEntity ride = rideAt(RideStatus.DRIVER_ACCEPTED);
        ride.setOtp("1111");
        ride.setOtpVerified(true);

        RideRequestEntity result = service.reassign(RIDE_ID, new AdminRideRequests.Reassign("drv-new", "no-show", ADMIN));

        assertEquals("drv-new", result.getDriverId());
        assertEquals(RideStatus.DRIVER_ASSIGNED, result.getStatus());
        assertEquals("4321", result.getOtp());
        assertEquals(false, result.getOtpVerified());
        Map<String, Object> meta = capturedMetadata("ADMIN_REASSIGNED", RideStatus.DRIVER_ACCEPTED, RideStatus.DRIVER_ASSIGNED);
        assertEquals("drv-old", meta.get("previousDriverId"));
        assertEquals("drv-new", meta.get("driverId"));
        assertEquals("no-show", meta.get("reason"));
        verify(eventPublisher).publish(RIDE_ID, "DRIVER_ASSIGNED", "DRIVER_ASSIGNED");
        verify(rideService).notifyRide(result, "DRIVER_ASSIGNED", Map.of("driverId", "drv-new"));
    }

    @Test
    void reassign_toAnotherDriver_dropsThePreviousLongPickupFee() {
        RideRequestEntity ride = rideAt(RideStatus.DRIVER_ACCEPTED);
        ride.setEstimatedFare(new java.math.BigDecimal("240.00"));
        ride.setLongPickupFee(new java.math.BigDecimal("40.00"));

        RideRequestEntity result = service.reassign(RIDE_ID, new AdminRideRequests.Reassign("drv-new", "x", ADMIN));

        assertEquals(0, new java.math.BigDecimal("200.00").compareTo(result.getEstimatedFare()));
        assertEquals(null, result.getLongPickupFee());
    }

    @Test
    void reassign_toTheSameDriver_keepsTheLongPickupFee() {
        RideRequestEntity ride = rideAt(RideStatus.DRIVER_ACCEPTED);
        ride.setEstimatedFare(new java.math.BigDecimal("240.00"));
        ride.setLongPickupFee(new java.math.BigDecimal("40.00"));

        RideRequestEntity result = service.reassign(RIDE_ID, new AdminRideRequests.Reassign("drv-old", "x", ADMIN));

        assertEquals(0, new java.math.BigDecimal("240.00").compareTo(result.getEstimatedFare()));
        assertEquals(0, new java.math.BigDecimal("40.00").compareTo(result.getLongPickupFee()));
    }

    @Test
    void reassign_startedRide_conflict() {
        rideAt(RideStatus.RIDE_STARTED);
        var e = assertThrows(ResponseStatusException.class,
                () -> service.reassign(RIDE_ID, new AdminRideRequests.Reassign("drv-new", "x", ADMIN)));
        assertStatus(HttpStatus.CONFLICT, e);
    }

    @Test
    void reassign_blankDriver_badRequest() {
        var e = assertThrows(ResponseStatusException.class,
                () -> service.reassign(RIDE_ID, new AdminRideRequests.Reassign(" ", "x", ADMIN)));
        assertStatus(HttpStatus.BAD_REQUEST, e);
    }

    // ── override fare ─────────────────────────────────────────────────────────

    @Test
    void overrideFare_completedRide_updatesRideAndTripHistory() {
        RideRequestEntity ride = rideAt(RideStatus.PAYMENT_PENDING);
        ride.setFinalFare(new BigDecimal("120.00"));
        TripHistoryEntity history = TripHistoryEntity.builder().id("h1").rideId(RIDE_ID).finalFare(new BigDecimal("120.00")).build();
        when(tripHistoryRepository.findByRideId(RIDE_ID)).thenReturn(Optional.of(history));

        RideRequestEntity result = service.overrideFare(RIDE_ID, new AdminRideRequests.OverrideFare(new Money("INR", new BigDecimal("80.00")), "goodwill", ADMIN));

        assertEquals(new BigDecimal("80.00"), result.getFinalFare());
        assertEquals(RideStatus.PAYMENT_PENDING, result.getStatus());
        assertEquals(new BigDecimal("80.00"), history.getFinalFare());
        Map<String, Object> meta = capturedMetadata("ADMIN_FARE_OVERRIDDEN", RideStatus.PAYMENT_PENDING, RideStatus.PAYMENT_PENDING);
        assertEquals(new BigDecimal("120.00"), meta.get("previousFare"));
        assertEquals(new BigDecimal("80.00"), meta.get("newFare"));
        assertEquals("goodwill", meta.get("reason"));
    }

    @Test
    void overrideFare_activeRide_conflict() {
        rideAt(RideStatus.RIDE_STARTED);
        var e = assertThrows(ResponseStatusException.class,
                () -> service.overrideFare(RIDE_ID, new AdminRideRequests.OverrideFare(new Money("INR", new BigDecimal("80.00")), "x", ADMIN)));
        assertStatus(HttpStatus.CONFLICT, e);
    }

    @Test
    void overrideFare_missingAmount_badRequest() {
        var e = assertThrows(ResponseStatusException.class,
                () -> service.overrideFare(RIDE_ID, new AdminRideRequests.OverrideFare(null, "x", ADMIN)));
        assertStatus(HttpStatus.BAD_REQUEST, e);
    }

    // ── cancellation fee ──────────────────────────────────────────────────────

    @Test
    void overrideCancellationFee_cancelledRide_updatesFeeAndAudits() {
        RideRequestEntity ride = rideAt(RideStatus.CANCELLED);
        ride.setCancellationFee(new BigDecimal("30.00"));

        RideRequestEntity result = service.overrideCancellationFee(RIDE_ID,
                new AdminRideRequests.OverrideCancellationFee(new Money("INR", new BigDecimal("0.00")), "waived", ADMIN));

        assertEquals(new BigDecimal("0.00"), result.getCancellationFee());
        Map<String, Object> meta = capturedMetadata("ADMIN_CANCELLATION_FEE_OVERRIDDEN", RideStatus.CANCELLED, RideStatus.CANCELLED);
        assertEquals(new BigDecimal("30.00"), meta.get("previousFee"));
        assertEquals(new BigDecimal("0.00"), meta.get("newFee"));
        assertEquals("waived", meta.get("reason"));
    }

    @Test
    void overrideCancellationFee_notCancelled_conflict() {
        rideAt(RideStatus.RIDE_COMPLETED);
        var e = assertThrows(ResponseStatusException.class,
                () -> service.overrideCancellationFee(RIDE_ID, new AdminRideRequests.OverrideCancellationFee(new Money("INR", new BigDecimal("10.00")), "x", ADMIN)));
        assertStatus(HttpStatus.CONFLICT, e);
    }

    @Test
    void overrideCancellationFee_negativeAmount_badRequest() {
        var e = assertThrows(ResponseStatusException.class,
                () -> service.overrideCancellationFee(RIDE_ID, new AdminRideRequests.OverrideCancellationFee(new Money("INR", new BigDecimal("-1.00")), "x", ADMIN)));
        assertStatus(HttpStatus.BAD_REQUEST, e);
    }

    // ── force complete ────────────────────────────────────────────────────────

    @Test
    void forceComplete_withoutFare_fallsBackToEstimate() {
        rideAt(RideStatus.RIDE_STARTED);

        RideRequestEntity result = service.forceComplete(RIDE_ID, new AdminRideRequests.ForceComplete(null, "app crash", ADMIN));

        assertEquals(RideStatus.RIDE_COMPLETED, result.getStatus());
        assertEquals(new BigDecimal("100.00"), result.getFinalFare());
        Map<String, Object> meta = capturedMetadata("ADMIN_FORCE_COMPLETED", RideStatus.RIDE_STARTED, RideStatus.RIDE_COMPLETED);
        assertEquals(new BigDecimal("100.00"), meta.get("finalFare"));
        assertEquals("app crash", meta.get("reason"));
        verify(eventPublisher).publish(RIDE_ID, "RIDE_COMPLETED", "RIDE_COMPLETED", null, Money.of(new BigDecimal("100.00"), "INR"));
        verify(rideService).syncTripHistory(result);
    }

    @Test
    void forceComplete_withFare_usesGivenFare() {
        rideAt(RideStatus.DRIVER_AT_PICKUP);
        RideRequestEntity result = service.forceComplete(RIDE_ID, new AdminRideRequests.ForceComplete(new Money("INR", new BigDecimal("55.50")), "x", ADMIN));
        assertEquals(new BigDecimal("55.50"), result.getFinalFare());
    }

    @Test
    void forceComplete_cancelledRide_conflict() {
        rideAt(RideStatus.CANCELLED);
        var e = assertThrows(ResponseStatusException.class,
                () -> service.forceComplete(RIDE_ID, new AdminRideRequests.ForceComplete(null, "x", ADMIN)));
        assertStatus(HttpStatus.CONFLICT, e);
    }

    @Test
    void forceComplete_alreadyCompleted_conflict() {
        rideAt(RideStatus.PAYMENT_COMPLETED);
        var e = assertThrows(ResponseStatusException.class,
                () -> service.forceComplete(RIDE_ID, new AdminRideRequests.ForceComplete(null, "x", ADMIN)));
        assertStatus(HttpStatus.CONFLICT, e);
    }

    // ── payment status ────────────────────────────────────────────────────────

    @ParameterizedTest
    @CsvSource({"SUCCESS,COMPLETED", "success,COMPLETED", "COMPLETED,COMPLETED", "FAILED,FAILED", "pending,PENDING"})
    void parsePaymentStatus_mapsAliases(String input, PaymentStatus expected) {
        assertEquals(expected, AdminRideService.parsePaymentStatus(input));
    }

    @Test
    void updatePaymentStatus_setsStatusAndMethod() {
        RideRequestEntity ride = rideAt(RideStatus.PAYMENT_PENDING);
        ride.setPaymentMethod("Cash");

        RideRequestEntity result = service.updatePaymentStatus(RIDE_ID,
                new AdminRideRequests.PaymentStatusUpdate("SUCCESS", "UPI", null, null));

        assertEquals(PaymentStatus.COMPLETED, result.getPaymentStatus());
        assertEquals("UPI", result.getPaymentMethod());
        assertEquals(RideStatus.PAYMENT_PENDING, result.getStatus());
        verify(lifecycleLogger).log(eq(RIDE_ID), eq("ADMIN_PAYMENT_STATUS_UPDATED"), any(), any(), any(), eq("ADMIN"), anyMap());
    }

    @Test
    void updatePaymentStatus_blankMethod_keepsExisting() {
        RideRequestEntity ride = rideAt(RideStatus.CLOSED);
        ride.setPaymentMethod("Cash");
        RideRequestEntity result = service.updatePaymentStatus(RIDE_ID,
                new AdminRideRequests.PaymentStatusUpdate("FAILED", " ", null, null));
        assertEquals(PaymentStatus.FAILED, result.getPaymentStatus());
        assertEquals("Cash", result.getPaymentMethod());
    }

    @Test
    void updatePaymentStatus_unknownValue_badRequest() {
        var e = assertThrows(ResponseStatusException.class, () -> service.updatePaymentStatus(RIDE_ID,
                new AdminRideRequests.PaymentStatusUpdate("REFUNDED", null, null, null)));
        assertStatus(HttpStatus.BAD_REQUEST, e);
        verify(rideRequestRepository, never()).findById(anyString());
    }
}
