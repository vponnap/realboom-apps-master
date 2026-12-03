package com.rider.admin.integration.ride;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.integration.IntegrationConstants;
import com.rider.admin.ride.dto.BookingRideView;
import com.rider.admin.shared.dto.PageResponse;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RideService admin API client: queries, raw paging, status vocabulary and write calls. */
class RideServiceClientTest {

    private static final String RIDE = "{\"id\":\"r1\",\"customerId\":\"c1\",\"driverId\":\"d1\",\"pickupAddress\":\"A\",\"dropAddress\":\"B\","
            + "\"pickupLat\":1.5,\"pickupLng\":2.5,\"estimatedFare\":80,\"finalFare\":95.5,\"status\":\"RIDE_COMPLETED\",\"otp\":\"1234\","
            + "\"otpVerified\":true,\"createdAt\":[2026,6,10,22,11,13,92248422],\"scheduledAt\":\"2026-06-11T10:00:00\","
            + "\"cancellationFee\":5,\"cancellationReason\":null,\"vehicleType\":\"AUTO\"}";

    private static RideServiceClient client(StubWebClient stub) {
        return new RideServiceClient(stub.client(), StubWebClient.callers(), Clock.fixed(Instant.parse("2026-06-15T10:00:00Z"), ZoneOffset.UTC));
    }

    @Test
    void trendAsksForTheSpanAndMapsEachDay() {
        StubWebClient stub = StubWebClient.always(Reply.ok("[{\"day\":\"2026-06-14\",\"requested\":5,\"completed\":3,\"cancelled\":1,\"revenue\":420.50},"
                + "{\"day\":\"2026-06-15\",\"requested\":0,\"completed\":0,\"cancelled\":0,\"revenue\":0.00}]"));

        List<RideTrendPoint> points = client(stub).trend(14);

        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/rides/trend?days=14");
        assertThat(points).hasSize(2);
        assertThat(points.get(0).requested()).isEqualTo(5);
        assertThat(points.get(0).completed()).isEqualTo(3);
        assertThat(points.get(0).cancelled()).isEqualTo(1);
        assertThat(points.get(0).revenue().value()).isEqualByComparingTo("420.50");
    }

    @Test
    void trendReadsADayWrittenAsADateArrayAndTreatsMissingNumbersAsZero() {
        // RideService writes other dates as arrays ([2026,11,6]); a day written that way must not break the dashboard
        StubWebClient stub = StubWebClient.always(Reply.ok("[{\"day\":[2026,11,6],\"requested\":2},{\"day\":\"2026-11-07T00:00:00\",\"completed\":1,\"revenue\":null}]"));

        List<RideTrendPoint> points = client(stub).trend(7);

        assertThat(points).hasSize(2);
        assertThat(points.get(0).day()).isEqualTo("2026-11-06");
        assertThat(points.get(0).requested()).isEqualTo(2);
        assertThat(points.get(0).revenue().value()).isEqualByComparingTo("0");
        assertThat(points.get(1).day()).isEqualTo("2026-11-07");
        assertThat(points.get(1).completed()).isEqualTo(1);
    }

    @Test
    void trendSkipsARowThatHasNoReadableDay() {
        StubWebClient stub = StubWebClient.always(Reply.ok("[{\"requested\":4},{\"day\":\"2026-11-07\",\"requested\":1}]"));

        assertThat(client(stub).trend(7)).extracting(RideTrendPoint::day).containsExactly("2026-11-07");
    }

    @Test
    void trendAnsweredWithSomethingThatIsNotAListIsABadGatewayNotACrash() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"status\":false,\"errorMsg\":\"x\"}"));

        assertThatThrownBy(() -> client(stub).trend(7))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void trendWhenRideServiceKeepsFailingIsUnavailable() {
        // A 5xx on a read is an outage the resilient caller reports as unavailable: a 503, like every other downstream read.
        StubWebClient stub = StubWebClient.always(Reply.status(HttpStatus.INTERNAL_SERVER_ERROR));

        assertThatThrownBy(() -> client(stub).trend(7))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE);
                    assertThat(e.getMessage()).contains(IntegrationConstants.RIDE_SERVICE).contains("temporarily unavailable");
                });
    }

    @Test
    void trendWithoutASpanLeavesTheChoiceToRideService() {
        StubWebClient stub = StubWebClient.always(Reply.ok("[]"));

        assertThat(client(stub).trend(null)).isEmpty();
        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/rides/trend");
    }

    @Test
    void findAllSendsOnlyNonNullFiltersAndMapsThePage() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"content\":[" + RIDE + "],\"totalElements\":21,\"totalPages\":3,\"currentPage\":1,\"pageSize\":10}"));
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("status", "completed");
        params.put("driverId", null);
        params.put("page", 1);

        PageResponse<BookingRideView> page = client(stub).findAll(params);

        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/rides?status=completed&page=1");
        assertThat(page.getTotalElements()).isEqualTo(21);
        assertThat(page.isFirst()).isFalse();
        assertThat(page.isLast()).isFalse();
        BookingRideView v = page.getContent().get(0);
        assertThat(v.getRideId()).isEqualTo("r1");
        assertThat(v.getStatus()).isEqualTo("completed");
        assertThat(v.getTotalAmount().value()).isEqualByComparingTo("95.5");
        assertThat(v.getFareAmount().value()).isEqualByComparingTo("80.0");
        assertThat(v.getOtpVerified()).isTrue();
        assertThat(v.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 6, 10, 22, 11, 13, 92248422));
        assertThat(v.getScheduledAt()).isEqualTo(LocalDateTime.of(2026, 6, 11, 10, 0));
        assertThat(v.getCancellationReason()).isNull();
    }

    @Test
    void findAllWithAnEmptyBodyIsAnEmptyLastPage() {
        PageResponse<BookingRideView> page = client(StubWebClient.always(Reply.ok(""))).findAll(Map.of("size", 7));
        assertThat(page.getContent()).isEmpty();
        assertThat(page.getPageSize()).isEqualTo(7);
        assertThat(page.isLast()).isTrue();
        assertThat(client(StubWebClient.always(Reply.ok(""))).findAll(Map.of()).getPageSize()).isEqualTo(20);
    }

    @Test
    void findAllRawPagesThroughEveryPageAndSendsTheDateBounds() {
        StubWebClient stub = StubWebClient.routed(r -> r.url().getRawQuery().contains("page=0")
                ? Reply.ok("{\"content\":[{\"id\":\"a\"},{\"id\":\"b\"}],\"totalPages\":2}")
                : Reply.ok("{\"content\":[{\"id\":\"c\"}],\"totalPages\":2}"));

        List<JsonNode> rides = client(stub).findAllRaw(Instant.parse("2026-06-01T00:00:00Z"), Instant.parse("2026-06-30T00:00:00Z"));

        assertThat(rides).extracting(n -> n.path("id").asText()).containsExactly("a", "b", "c");
        assertThat(stub.seen()).hasSize(2);
        assertThat(stub.last()).contains("from=2026-06-01T00:00:00Z").contains("to=2026-06-30T00:00:00Z");
        assertThat(client(StubWebClient.always(Reply.ok(""))).findAllRaw(null, null)).isEmpty();
    }

    @Test
    void statusVocabularyMapsRideServiceStatusesToTheAdminUi() {
        assertThat(RideServiceClient.toUiStatus(null)).isEqualTo("pending");
        assertThat(RideServiceClient.toUiStatus("CREATED")).isEqualTo("pending");
        assertThat(RideServiceClient.toUiStatus("SCHEDULED")).isEqualTo("scheduled");
        for (String s : List.of("RIDE_COMPLETED", "PAYMENT_PENDING", "PAYMENT_COMPLETED", "PAYMENT_FAILED", "CLOSED")) {
            assertThat(RideServiceClient.toUiStatus(s)).isEqualTo("completed");
        }
        for (String s : List.of("CANCELLED", "EXPIRED", "NO_DRIVER")) {
            assertThat(RideServiceClient.toUiStatus(s)).isEqualTo("cancelled");
        }
        assertThat(RideServiceClient.toUiStatus("ARRIVED")).isEqualTo("in_progress");
    }

    @Test
    void findByIdFallsBackToEstimatedFareAndZeroAndMissingBodyIsNull() {
        BookingRideView est = client(StubWebClient.always(Reply.ok("{\"id\":\"r\",\"estimatedFare\":60,\"otpVerified\":\"x\"}"))).findById("r");
        assertThat(est.getTotalAmount().value()).isEqualByComparingTo("60");
        assertThat(est.getOtpVerified()).isNull();
        assertThat(client(StubWebClient.always(Reply.ok("{\"id\":\"r\"}"))).findById("r").getTotalAmount().value()).isZero();
        assertThat(client(StubWebClient.always(Reply.ok(""))).findById("r")).isNull();
    }

    @Test
    void writesPostToTheActionPathWithoutNullFields() {
        StubWebClient stub = StubWebClient.always(Reply.ok(RIDE));
        RideServiceClient c = client(stub);

        c.cancel("r1", "why", "a1");
        assertThat(stub.last()).isEqualTo("POST /api/v1/internal/admin/rides/r1/cancel");
        assertThat(stub.bodyOf(stub.seen().get(0))).contains("\"reason\":\"why\"").contains("\"adminUserId\":\"a1\"");

        c.reassign("r1", "d2", "why", "a1");
        assertThat(stub.last()).endsWith("/r1/reassign");
        c.overrideFare("r1", Money.of(new BigDecimal("12.5"), "INR"), "why", "a1");
        assertThat(stub.last()).endsWith("/r1/override-fare");
        c.overrideCancellationFee("r1", Money.of(new BigDecimal("3"), "INR"), "why", "a1");
        assertThat(stub.last()).endsWith("/r1/cancellation-fee");
        c.forceComplete("r1", null, "why", "a1");
        assertThat(stub.last()).endsWith("/r1/force-complete");
        assertThat(stub.bodyOf(stub.seen().get(4))).doesNotContain("finalFare");
        c.updatePaymentStatus("r1", "SUCCESS", "CASH", "a1");
        assertThat(stub.last()).endsWith("/r1/payment-status");
        assertThat(stub.bodyOf(stub.seen().get(5))).contains("\"paymentStatus\":\"SUCCESS\"");
    }

    @Test
    void downstreamRejectionIsTranslatedAndAWriteIsNotRetried() {
        StubWebClient bad = StubWebClient.always(new Reply(HttpStatus.BAD_REQUEST, "{\"message\":\"already cancelled\"}"));
        assertThatThrownBy(() -> client(bad).cancel("r1", "x", "a")).isInstanceOfSatisfying(riderException.class, e -> {
            assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_REQUEST);
            assertThat(e.getMessage()).isEqualTo("already cancelled");
        });
        assertThat(bad.seen()).hasSize(1);

        StubWebClient down = StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> client(down).cancel("r1", "x", "a")).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(down.seen()).hasSize(1);
    }
}
