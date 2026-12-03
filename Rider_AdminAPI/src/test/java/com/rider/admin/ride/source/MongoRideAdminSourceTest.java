package com.rider.admin.ride.source;





import com.rider.admin.shared.money.Money;
import com.rider.admin.shared.money.MoneyProperties;
import org.bson.types.Decimal128;
import java.math.BigDecimal;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import org.bson.Document;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.data.mongodb.core.query.Query;
import org.springframework.data.mongodb.core.query.Update;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyMap;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** The legacy Mongo ride source (rider.ride.authoritative-source=false) and its delegation to RideService when true. */
class MongoRideAdminSourceTest {

    private static final Clock CLOCK = Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC);

    private MongoTemplate mongo;
    private RideServiceClient rideService;
    private MongoRideAdminSource legacy;
    private MongoRideAdminSource authoritative;

    @BeforeEach
    void setUp() {
        mongo = mock(MongoTemplate.class);
        rideService = mock(RideServiceClient.class);
        legacy = new MongoRideAdminSource(mongo, rideService, false, CLOCK, new MoneyProperties());
        authoritative = new MongoRideAdminSource(mongo, rideService, true, CLOCK, new MoneyProperties());
    }

    private static Document ride(String id, String status, String driverId, String userId, String vehicleType, LocalDateTime createdAt) {
        Document d = new Document("_id", id).append("status", status).append("driverId", driverId).append("userId", userId)
                .append("vehicleType", vehicleType).append("createdAt", createdAt).append("totalAmount", 120).append("otpVerified", true);
        return d;
    }

    private void stubCollections(List<Document> requests, List<Document> trips) {
        when(mongo.find(any(Query.class), eq(Document.class), eq("ride_requests"))).thenReturn(requests);
        when(mongo.find(any(Query.class), eq(Document.class), eq("trip_history"))).thenReturn(trips);
    }

    // ── authoritative: pure delegation ──────────────────────────────────────

    @Test
    void authoritativeSourceDelegatesEveryOperationToRideServiceAndNeverTouchesMongo() {
        PageResponse<BookingRideView> page = new PageResponse<>();
        when(rideService.findAll(anyMap())).thenReturn(page);
        BookingRideView view = BookingRideView.builder().build();
        when(rideService.findById("r")).thenReturn(view);
        when(rideService.overrideFare("r", Money.of(new BigDecimal("9.0"), "INR"), "why", "a")).thenReturn(view);
        when(rideService.overrideCancellationFee("r", Money.of(new BigDecimal("2.0"), "INR"), "why", "a")).thenReturn(view);
        when(rideService.forceComplete("r", Money.of(new BigDecimal("5.0"), "INR"), "why", "a")).thenReturn(view);
        when(rideService.reassign("r", "d", "why", "a")).thenReturn(view);
        when(rideService.cancel("r", "why", "a")).thenReturn(view);

        assertThat(authoritative.findAll("d", "u", "s", "v", null, null, 1, 5)).isSameAs(page);
        assertThat(authoritative.findById("r")).isSameAs(view);
        assertThat(authoritative.overrideFare("r", Money.of(new BigDecimal("9.0"), "INR"), "why", "a")).isSameAs(view);
        assertThat(authoritative.overrideCancellationFee("r", Money.of(new BigDecimal("2.0"), "INR"), "why", "a")).isSameAs(view);
        assertThat(authoritative.forceComplete("r", "why", Money.of(new BigDecimal("5.0"), "INR"), "a")).isSameAs(view);
        assertThat(authoritative.reassign("r", "d", "why", "a")).isSameAs(view);
        assertThat(authoritative.cancel("r", "why", "a")).isSameAs(view);

        @SuppressWarnings("unchecked") ArgumentCaptor<Map<String, Object>> params = ArgumentCaptor.forClass(Map.class);
        verify(rideService).findAll(params.capture());
        assertThat(params.getValue()).containsEntry("customerId", "u").containsEntry("driverId", "d").containsEntry("page", 1).containsEntry("size", 5);
        verifyNoInteractions(mongo);
    }

    // ── legacy listing ──────────────────────────────────────────────────────

    @Test
    void legacyListMergesRidesAndTripsDedupesFiltersSortsAndPaginates() {
        LocalDateTime base = LocalDateTime.of(2026, 6, 10, 10, 0);
        Document newest = ride("r1", "COMPLETED", "d1", "u1", "AUTO", base.plusDays(2));
        Document older = ride("r2", "PENDING", "d2", "u2", "BIKE", base);
        Document trip = new Document("rideId", "r3").append("status", "STARTED").append("driverId", "d1").append("userId", "u1")
                .append("vehicleType", "AUTO").append("timestamp", base.plusDays(1));
        Document duplicateTrip = new Document("rideId", "r1").append("status", "COMPLETED");
        stubCollections(List.of(older, newest), List.of(trip, duplicateTrip));
        when(mongo.findById(any(), eq(Document.class), eq("drivers"))).thenReturn(new Document("name", "Dee").append("vehicleNumber", "KA01"));
        when(mongo.findById(any(), eq(Document.class), eq("users"))).thenReturn(new Document("fullName", "Uma"));

        PageResponse<BookingRideView> all = legacy.findAll(null, null, null, null, null, null, 0, 10);
        assertThat(all.getContent()).extracting(BookingRideView::getRideId).containsExactly("r1", "r3", "r2");
        BookingRideView first = all.getContent().get(0);
        assertThat(first.getStatus()).isEqualTo("completed");
        assertThat(first.getUser().getName()).isEqualTo("Uma");
        assertThat(first.getDriver().getName()).isEqualTo("Dee");
        assertThat(first.getVehicleNumber()).isEqualTo("KA01");
        assertThat(first.getSource()).isEqualTo("ride_requests");
        assertThat(all.getContent().get(1).getSource()).isEqualTo("trip_history");
        assertThat(all.getContent().get(1).getStatus()).isEqualTo("in_progress");

        PageResponse<BookingRideView> paged = legacy.findAll(null, null, null, null, null, null, 1, 2);
        assertThat(paged.getContent()).extracting(BookingRideView::getRideId).containsExactly("r2");
        assertThat(paged.getTotalElements()).isEqualTo(3);

        assertThat(legacy.findAll("d1", null, null, null, null, null, 0, 10).getContent()).extracting(BookingRideView::getRideId).containsExactly("r1", "r3");
        assertThat(legacy.findAll(null, "u2", null, null, null, null, 0, 10).getContent()).extracting(BookingRideView::getRideId).containsExactly("r2");
        assertThat(legacy.findAll(null, null, null, "BIKE", null, null, 0, 10).getContent()).extracting(BookingRideView::getRideId).containsExactly("r2");
        assertThat(legacy.findAll(null, null, "started", null, null, null, 0, 10).getContent()).extracting(BookingRideView::getRideId).containsExactly("r3");
        assertThat(legacy.findAll(null, null, "driver_assigned", null, null, null, 0, 10).getContent()).extracting(BookingRideView::getRideId).containsExactly("r3");
        assertThat(legacy.findAll(null, null, "completed", null, null, null, 0, 10).getContent()).extracting(BookingRideView::getRideId).containsExactly("r1");
        assertThat(legacy.findAll(null, null, "cancelled_by_user", null, null, null, 0, 10).getContent()).isEmpty();
    }

    @Test
    void legacyListFiltersByCreationWindowAndKeepsRidesWithoutADate() {
        LocalDateTime base = LocalDateTime.of(2026, 6, 10, 10, 0);
        Document inside = ride("in", "PENDING", null, null, null, base);
        Document before = ride("early", "PENDING", null, null, null, base.minusDays(5));
        Document after = ride("late", "PENDING", null, null, null, base.plusDays(5));
        Document undated = new Document("_id", "nodate").append("status", "weird");
        stubCollections(List.of(inside, before, after, undated), List.of());

        Instant from = base.minusDays(1).toInstant(ZoneOffset.UTC);
        Instant to = base.plusDays(1).toInstant(ZoneOffset.UTC);
        List<BookingRideView> out = legacy.findAll(" ", " ", " ", " ", from, to, -3, 0).getContent();

        assertThat(out).extracting(BookingRideView::getRideId).containsExactly("in");
        PageResponse<BookingRideView> noWindow = legacy.findAll(null, null, null, null, from, null, 0, 10);
        assertThat(noWindow.getContent()).extracting(BookingRideView::getRideId).contains("in", "late", "nodate").doesNotContain("early");
        assertThat(legacy.findAll(null, null, null, null, null, to, 0, 10).getContent()).extracting(BookingRideView::getRideId)
                .contains("in", "early", "nodate").doesNotContain("late");
        BookingRideView unknownStatus = legacy.findAll(null, null, "weird", null, null, null, 0, 10).getContent().get(0);
        assertThat(unknownStatus.getStatus()).isEqualTo("weird");
    }

    // ── legacy reads ────────────────────────────────────────────────────────

    @Test
    void legacyFindByIdPrefersRideRequestsThenTripHistoryThenIsNotFound() {
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("ride_requests"))).thenReturn(ride("r1", "CANCELLED_BY_ADMIN", null, null, null, null));
        assertThat(legacy.findById("r1").getStatus()).isEqualTo("cancelled");

        when(mongo.findOne(any(Query.class), eq(Document.class), eq("ride_requests"))).thenReturn(null);
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("trip_history"))).thenReturn(new Document("rideId", "r2").append("status", "SCHEDULED"));
        BookingRideView trip = legacy.findById("r2");
        assertThat(trip.getRideId()).isEqualTo("r2");
        assertThat(trip.getStatus()).isEqualTo("scheduled");

        when(mongo.findOne(any(Query.class), eq(Document.class), eq("trip_history"))).thenReturn(null);
        assertThatThrownBy(() -> legacy.findById("none")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void tripHistoryRowWithOnlyAnIdFieldStillGetsARideId() {
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("ride_requests"))).thenReturn(null);
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("trip_history"))).thenReturn(new Document("id", "legacy-1"));
        assertThat(legacy.findById("legacy-1").getRideId()).isEqualTo("legacy-1");
    }

    // ── legacy writes ───────────────────────────────────────────────────────

    private void existingRide(String id, String status) {
        Document d = ride(id, status, null, null, null, null);
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("ride_requests"))).thenReturn(d);
    }

    private Update lastUpdate() {
        ArgumentCaptor<Update> update = ArgumentCaptor.forClass(Update.class);
        verify(mongo, times(2)).updateFirst(any(Query.class), update.capture(), any(String.class));
        return update.getValue();
    }

    @SuppressWarnings("unchecked")
    private static Map<String, Object> setFields(Update update) {
        return (Map<String, Object>) update.getUpdateObject().get("$set");
    }

    @Test
    void overrideFareOnlyForCompletedRidesAndUpdatesBothCollections() {
        existingRide("r1", "COMPLETED");
        legacy.overrideFare("r1", Money.of(new BigDecimal("99.0"), "INR"), "goodwill", "admin-1");
        assertThat(setFields(lastUpdate())).containsEntry("totalAmount", new Decimal128(new BigDecimal("99.0")))
                .containsEntry("totalAmountCurrency", "INR").containsEntry("overriddenFareCurrency", "INR")
                .containsEntry("fareOverridden", true)
                .containsEntry("overriddenBy", "admin-1").containsEntry("overrideReason", "goodwill");
        verify(mongo).updateFirst(any(Query.class), any(Update.class), eq("ride_requests"));
        verify(mongo).updateFirst(any(Query.class), any(Update.class), eq("trip_history"));
    }

    @Test
    void overrideFareOnANonCompletedRideIsRejectedWithoutWriting() {
        existingRide("r1", "PENDING");
        assertThatThrownBy(() -> legacy.overrideFare("r1", Money.of(new BigDecimal("99.0"), "INR"), "x", "a")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST));
        verify(mongo, never()).updateFirst(any(Query.class), any(Update.class), any(String.class));
    }

    @Test
    void overrideCancellationFeeOnlyForCancelledRides() {
        existingRide("r1", "CANCELLED");
        legacy.overrideCancellationFee("r1", Money.of(new BigDecimal("15.0"), "INR"), "late", "admin-1");
        assertThat(setFields(lastUpdate())).containsEntry("cancellationFee", new Decimal128(new BigDecimal("15.0")))
                .containsEntry("cancellationFeeCurrency", "INR").containsEntry("cancellationFeeBy", "admin-1");

        existingRide("r2", "COMPLETED");
        assertThatThrownBy(() -> legacy.overrideCancellationFee("r2", Money.of(new BigDecimal("1.0"), "INR"), "x", "a")).isInstanceOf(riderException.class);
    }

    @Test
    void forceCompleteStampsCompletionTimeAndOptionallyTheFare() {
        existingRide("r1", "STARTED");
        legacy.forceComplete("r1", "stuck", Money.of(new BigDecimal("75.0"), "INR"), "admin-1");
        assertThat(setFields(lastUpdate())).containsEntry("status", "COMPLETED").containsEntry("totalAmount", new Decimal128(new BigDecimal("75.0")))
                .containsEntry("totalAmountCurrency", "INR")
                .containsEntry("completedAt", LocalDateTime.of(2026, 6, 15, 10, 0));

        org.mockito.Mockito.clearInvocations(mongo);
        existingRide("r1", "STARTED");
        legacy.forceComplete("r1", "stuck", null, "admin-1");
        assertThat(setFields(lastUpdate())).containsEntry("status", "COMPLETED").doesNotContainKey("totalAmount");
    }

    @Test
    void reassignCopiesTheNewDriversVehicleAndRequiresBothDriverAndRide() {
        existingRide("r1", "PENDING");
        when(mongo.findById("d2", Document.class, "drivers")).thenReturn(new Document("vehicleNumber", "KA09").append("vehicleModel", "Bajaj").append("vehicleType", "AUTO"));

        legacy.reassign("r1", "d2", "closer", "admin-1");

        assertThat(setFields(lastUpdate())).containsEntry("driverId", "d2").containsEntry("vehicleNumber", "KA09")
                .containsEntry("status", "DRIVER_ASSIGNED").containsEntry("adminReassignedBy", "admin-1");

        assertThatThrownBy(() -> legacy.reassign("r1", "ghost", "x", "a")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void cancelMarksTheRideCancelledByTheAdmin() {
        existingRide("r1", "PENDING");
        legacy.cancel("r1", "customer asked", "admin-1");
        assertThat(setFields(lastUpdate())).containsEntry("status", "CANCELLED").containsEntry("cancelReason", "customer asked")
                .containsEntry("cancelledBy", "admin-1");
    }

    @Test
    void writingToAMissingRideIsNotFound() {
        when(mongo.findOne(any(Query.class), eq(Document.class), eq("ride_requests"))).thenReturn(null);
        assertThatThrownBy(() -> legacy.cancel("none", "x", "a")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
        assertThatThrownBy(() -> legacy.forceComplete("none", "x", null, "a")).isInstanceOf(riderException.class);
        verify(mongo, never()).updateFirst(any(Query.class), any(Update.class), any(String.class));
    }
}
