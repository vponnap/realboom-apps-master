package com.rider.admin.ridedispute.adapter.out.ride;

import com.rider.admin.ridedispute.domain.DisputeResolution;
import com.rider.admin.ridedispute.domain.DisputeStatus;
import com.rider.admin.ridedispute.domain.DisputedRide;
import com.rider.admin.ridedispute.domain.DisputedRidePage;
import com.rider.admin.ridedispute.domain.ResolveDisputeCommand;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneId;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** RideService dispute API client: request shape, mapping, retry policy and error translation. */
class RideServiceDisputeClientTest {

    private static final String RIDE = "{\"id\":\"r1\",\"status\":\"RIDE_COMPLETED\",\"cityCode\":\"BLR\",\"vehicleType\":\"AUTO\","
            + "\"customerId\":\"c1\",\"driverId\":\"d1\",\"pickupAddress\":\"A\",\"dropAddress\":\"B\",\"pickupLat\":12.9,"
            + "\"pickupLng\":77.5,\"dropLat\":12.95,\"dropLng\":77.6,\"actualDropLat\":12.92,\"actualDropLng\":77.55,"
            + "\"estimatedFare\":180.25,\"finalFare\":\"150.50\",\"waitingCharge\":6,\"paymentMethod\":\"CASH\","
            + "\"paymentStatus\":\"PENDING\",\"disputeStatus\":\"OPEN\",\"disputeReason\":\"EARLY_DROP_TIMEOUT\","
            + "\"disputeOpenedAt\":\"2026-11-08T09:30:00Z\",\"disputeResolvedAt\":null,\"disputeResolvedBy\":\"\","
            + "\"earlyDropRequestedAt\":[2026,11,8,14,55,0],\"createdAt\":\"2026-11-08T14:00:00\",\"otp\":\"1234\"}";

    private static RideServiceDisputeClient client(StubWebClient stub) {
        return new RideServiceDisputeClient(stub.client(), StubWebClient.callers(),
                Clock.fixed(Instant.parse("2026-11-08T10:00:00Z"), ZoneId.of("Asia/Kolkata")));
    }

    @Test
    void listAsksForTheFilteredPageAndMapsEveryField() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"content\":[" + RIDE + "],\"totalElements\":41,\"totalPages\":3,"
                + "\"currentPage\":1,\"pageSize\":20}"));

        DisputedRidePage page = client(stub).findDisputes(DisputeStatus.OPEN, 1, 20);

        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/rides/disputes?status=OPEN&page=1&size=20");
        assertThat(page.totalElements()).isEqualTo(41);
        assertThat(page.totalPages()).isEqualTo(3);
        assertThat(page.page()).isEqualTo(1);
        assertThat(page.size()).isEqualTo(20);
        DisputedRide ride = page.content().get(0);
        assertThat(ride.id()).isEqualTo("r1");
        assertThat(ride.cityCode()).isEqualTo("BLR");
        assertThat(ride.actualDropLat()).isEqualTo(12.92);
        assertThat(ride.estimatedFare()).isEqualByComparingTo("180.25");
        assertThat(ride.finalFare()).isEqualByComparingTo("150.50");
        assertThat(ride.waitingCharge()).isEqualByComparingTo("6");
        assertThat(ride.disputeReason()).isEqualTo("EARLY_DROP_TIMEOUT");
        assertThat(ride.disputeOpenedAt()).isEqualTo(Instant.parse("2026-11-08T09:30:00Z"));
        assertThat(ride.disputeResolvedAt()).isNull();
        assertThat(ride.disputeResolvedBy()).isNull();
        // zone-less values are wall-clock time of the legacy zone (IST)
        assertThat(ride.earlyDropRequestedAt()).isEqualTo(Instant.parse("2026-11-08T09:25:00Z"));
        assertThat(ride.createdAt()).isEqualTo(Instant.parse("2026-11-08T08:30:00Z"));
        assertThat(ride.startedAt()).isNull();
    }

    @Test
    void listReadsSpringPageNamesAndFallsBackWhenTheyAreMissing() {
        StubWebClient springPage = StubWebClient.always(Reply.ok("{\"content\":[{\"id\":\"r2\",\"finalFare\":\"n/a\"}],\"number\":2,\"size\":10}"));
        DisputedRidePage page = client(springPage).findDisputes(DisputeStatus.RESOLVED_ACCEPTED, 2, 10);
        assertThat(page.page()).isEqualTo(2);
        assertThat(page.size()).isEqualTo(10);
        assertThat(page.totalElements()).isEqualTo(1);
        assertThat(page.totalPages()).isEqualTo(1);
        assertThat(page.content().get(0).finalFare()).isNull();
        assertThat(page.content().get(0).pickupLat()).isNull();

        StubWebClient bare = StubWebClient.always(Reply.ok("{}"));
        DisputedRidePage empty = client(bare).findDisputes(DisputeStatus.OPEN, 0, 20);
        assertThat(empty.content()).isEmpty();
        assertThat(empty.totalPages()).isZero();
        assertThat(empty.size()).isEqualTo(20);
    }

    @Test
    void anEmptyListAnswerIsAnEmptyPage() {
        StubWebClient stub = StubWebClient.always(new Reply(HttpStatus.OK, ""));
        DisputedRidePage page = client(stub).findDisputes(DisputeStatus.OPEN, 0, 20);
        assertThat(page.content()).isEmpty();
        assertThat(page.totalElements()).isZero();
    }

    @Test
    void aListAnswerThatIsNotAPageIsABadGateway() {
        StubWebClient stub = StubWebClient.always(Reply.ok("[1,2]"));
        assertThatThrownBy(() -> client(stub).findDisputes(DisputeStatus.OPEN, 0, 20))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }

    @Test
    void listIsRetriedOnceThenRideDownIs503() {
        StubWebClient stub = StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> client(stub).findDisputes(DisputeStatus.OPEN, 0, 20))
                .isInstanceOf(riderException.class);
        StubWebClient refused = StubWebClient.routed(r -> { throw new org.springframework.web.reactive.function.client.WebClientRequestException(
                new java.net.ConnectException("refused"), r.method(), r.url(), new org.springframework.http.HttpHeaders()); });
        assertThatThrownBy(() -> client(refused).findDisputes(DisputeStatus.OPEN, 0, 20))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(refused.seen()).hasSizeGreaterThan(1);
    }

    @Test
    void resolvePatchesOnceWithTheBodyAndActorHeader() {
        StubWebClient stub = StubWebClient.always(Reply.ok(RIDE.replace("\"OPEN\"", "\"RESOLVED_ADJUSTED\"")));

        DisputedRide ride = client(stub).resolve(new ResolveDisputeCommand("r1", DisputeResolution.ADJUST,
                new BigDecimal("150.50"), "INR", "agreed", "admin-7"));

        assertThat(stub.last()).isEqualTo("PATCH /api/v1/internal/admin/rides/r1/dispute");
        ClientRequest request = stub.seen().get(0);
        assertThat(request.headers().getFirst("X-User-Id")).isEqualTo("admin-7");
        assertThat(stub.bodyOf(request)).isEqualTo("{\"resolution\":\"ADJUST\",\"finalFare\":{\"code\":\"INR\",\"value\":150.50},\"note\":\"agreed\"}");
        assertThat(ride.disputeStatus()).isEqualTo("RESOLVED_ADJUSTED");
    }

    @Test
    void resolveWithoutFareOrActorSendsNeither() {
        StubWebClient stub = StubWebClient.always(Reply.ok(RIDE));

        client(stub).resolve(new ResolveDisputeCommand("r1", DisputeResolution.REFUND, null, null, "waive", " "));

        ClientRequest request = stub.seen().get(0);
        assertThat(request.headers().containsKey("X-User-Id")).isFalse();
        assertThat(stub.bodyOf(request)).isEqualTo("{\"resolution\":\"REFUND\",\"note\":\"waive\"}");
    }

    @Test
    void resolveIsNeverRetriedAndKeepsRideServiceRefusals() {
        StubWebClient down = StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE));
        assertThatThrownBy(() -> client(down).resolve(new ResolveDisputeCommand("r1", DisputeResolution.ACCEPT, null, null, "n", "a")))
                .isInstanceOf(riderException.class);
        assertThat(down.seen()).hasSize(1);

        StubWebClient conflict = StubWebClient.always(new Reply(HttpStatus.CONFLICT, "{\"errorMsg\":\"Ride has no open dispute\"}"));
        assertThatThrownBy(() -> client(conflict).resolve(new ResolveDisputeCommand("r1", DisputeResolution.ACCEPT, null, null, "n", "a")))
                .isInstanceOfSatisfying(riderException.class, e -> {
                    assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(e.getMessage()).isEqualTo("Ride has no open dispute");
                });

        StubWebClient missing = StubWebClient.always(new Reply(HttpStatus.NOT_FOUND, "{\"message\":\"Ride not found\"}"));
        assertThatThrownBy(() -> client(missing).resolve(new ResolveDisputeCommand("r9", DisputeResolution.ACCEPT, null, null, "n", "a")))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.NOT_FOUND));
    }

    @Test
    void resolveWithAnUnreadableOrEmptyAnswerIsABadGateway() {
        StubWebClient empty = StubWebClient.always(new Reply(HttpStatus.OK, ""));
        assertThatThrownBy(() -> client(empty).resolve(new ResolveDisputeCommand("r1", DisputeResolution.ACCEPT, null, null, "n", "a")))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
        StubWebClient text = StubWebClient.always(Reply.ok("\"done\""));
        assertThatThrownBy(() -> client(text).resolve(new ResolveDisputeCommand("r1", DisputeResolution.ACCEPT, null, null, "n", "a")))
                .isInstanceOfSatisfying(riderException.class, e -> assertThat(e.getHttpStatus()).isEqualTo(HttpStatus.BAD_GATEWAY));
    }
}
