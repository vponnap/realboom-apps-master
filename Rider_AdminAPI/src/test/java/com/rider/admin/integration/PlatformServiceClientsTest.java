package com.rider.admin.integration;



import com.rider.admin.shared.money.Money;
import java.math.BigDecimal;
import com.fasterxml.jackson.databind.JsonNode;
import com.rider.admin.fare.model.FareConfig;
import com.rider.admin.integration.customer.CustomerServiceClient;
import com.rider.admin.integration.dispatch.DispatchServiceClient;
import com.rider.admin.integration.payment.PaymentServiceClient;
import com.rider.admin.integration.pricing.PricingServiceClient;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Dispatch, Customer, Payment, Pricing and registry clients: request shape, batching and error translation. */
class PlatformServiceClientsTest {

    private static void assertStatus(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(expected));
    }

    // ── Dispatch ────────────────────────────────────────────────────────────

    private static DispatchServiceClient dispatch(StubWebClient stub) {
        return new DispatchServiceClient(stub.client(), StubWebClient.callers());
    }

    @Test
    void dispatchDriversByIdsBatchesAndDeduplicates() {
        StubWebClient stub = StubWebClient.always(Reply.ok("[{\"id\":\"d1\"},{\"id\":\"d2\"}]"));
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < IntegrationConstants.DISPATCH_MAX_BATCH + 1; i++) ids.add("d" + i);
        ids.add("d1");
        ids.add(" ");
        ids.add(null);

        Map<String, JsonNode> drivers = dispatch(stub).driversByIds(ids);

        assertThat(drivers).containsOnlyKeys("d1", "d2");
        assertThat(stub.seen()).hasSize(2);
        assertThat(dispatch(StubWebClient.always(Reply.ok("[]"))).driversByIds(List.of())).isEmpty();
    }

    @Test
    void dispatchDriversByPhonesAndEventSummaryKeyTheirRows() {
        StubWebClient phones = StubWebClient.always(Reply.ok("[{\"phoneNumber\":\"+91\",\"id\":\"d\"}]"));
        assertThat(dispatch(phones).driversByPhones(List.of("+91"))).containsOnlyKeys("+91");
        assertThat(phones.last()).contains("phones=").startsWith("GET /api/v1/internal/admin/drivers");

        StubWebClient events = StubWebClient.always(Reply.ok("[{\"driverId\":\"d\",\"accepted\":2}]"));
        assertThat(dispatch(events).eventSummary(List.of("d")).get("d").path("accepted").asInt()).isEqualTo(2);
        assertThat(events.last()).contains("driverIds=d");
    }

    @Test
    void dispatchDriversPageSendsTrimmedSearchOnlyWhenPresent() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"content\":[]}"));
        dispatch(stub).driversPage("  asha ", 2, 10);
        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/drivers/page?page=2&size=10&search=asha");
        dispatch(stub).driversPage(" ", 0, 5);
        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/drivers/page?page=0&size=5");
    }

    @Test
    void dispatchStatsSendsTheDateBounds() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"total\":3}"));
        assertThat(dispatch(stub).stats(Instant.parse("2026-06-01T00:00:00Z"), Instant.parse("2026-06-02T00:00:00Z")).path("total").asInt()).isEqualTo(3);
        assertThat(stub.last()).contains("createdFrom=2026-06-01T00:00:00Z").contains("createdTo=2026-06-02T00:00:00Z");
        dispatch(stub).stats(null, null);
        assertThat(stub.last()).endsWith("/stats");
    }

    @Test
    void dispatchUpsertIsBestEffortAndNeverThrows() {
        StubWebClient ok = StubWebClient.always(Reply.ok("{\"id\":\"d\"}"));
        Optional<JsonNode> out = dispatch(ok).upsertByPhone("+91", "N", "e@x.com", "AUTO", "KA01", true);
        assertThat(out).isPresent();
        assertThat(ok.bodyOf(ok.seen().get(0))).contains("\"active\":true").contains("\"vehicleNumber\":\"KA01\"");
        dispatch(ok).upsertByPhone("+91", null, null, null, null, null);
        assertThat(ok.bodyOf(ok.seen().get(1))).isEqualTo("{\"phoneNumber\":\"+91\"}");

        StubWebClient down = StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE));
        assertThat(dispatch(down).upsertByPhone("+91", null, null, null, null, null)).isEmpty();
        assertThat(down.seen()).hasSize(1);
    }

    @Test
    void dispatchReadOutageIsA503() {
        assertStatus(() -> dispatch(StubWebClient.always(Reply.status(HttpStatus.BAD_GATEWAY))).stats(null, null), HttpStatus.SERVICE_UNAVAILABLE);
    }

    // ── Customer ────────────────────────────────────────────────────────────

    @Test
    void customerDriverRatingsAreBatchedAndKeyedByDriver() {
        StubWebClient stub = StubWebClient.always(Reply.ok("[{\"driverId\":\"a\",\"averageRating\":4.5,\"ratingCount\":2}]"));
        CustomerServiceClient client = new CustomerServiceClient(stub.client(), StubWebClient.callers());
        List<String> ids = new ArrayList<>();
        for (int i = 0; i < IntegrationConstants.CUSTOMER_MAX_BATCH + 1; i++) ids.add("d" + i);

        Map<String, JsonNode> ratings = client.driverRatings(ids);

        assertThat(ratings.get("a").path("averageRating").asDouble()).isEqualTo(4.5);
        assertThat(stub.seen()).hasSize(2);
        assertThat(client.driverRatings(List.of(" "))).isEmpty();
        assertThat(stub.seen()).hasSize(2);
    }

    // ── Payment ─────────────────────────────────────────────────────────────

    private static PaymentServiceClient payment(StubWebClient stub) {
        return new PaymentServiceClient(stub.client(), StubWebClient.callers());
    }

    @Test
    void paymentCallsHitTheRightPathsAndSkipNullParameters() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"ok\":true}"));
        PaymentServiceClient client = payment(stub);
        Map<String, Object> params = new LinkedHashMap<>();
        params.put("status", "CAPTURED");
        params.put("method", null);

        client.list(params);
        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/payments?status=CAPTURED");
        client.get("p1");
        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/admin/payments/p1");
        client.transitions("p1");
        assertThat(stub.last()).endsWith("/p1/transitions");
        client.reconcile("p1");
        assertThat(stub.last()).isEqualTo("POST /api/v1/internal/admin/payments/p1/reconcile");
        client.summary("2026-06-01T00:00:00Z", "2026-06-02T00:00:00Z");
        assertThat(stub.last()).contains("/summary?from=2026-06-01T00:00:00Z&to=2026-06-02T00:00:00Z");
        client.summary(null, null);
        assertThat(stub.last()).endsWith("/summary");

        client.refund("p1", null, null, "a1", "key-1");
        assertThat(stub.last()).endsWith("/p1/refund");
        assertThat(stub.seen().get(stub.seen().size() - 1).headers().getFirst(PaymentServiceClient.IDEMPOTENCY_KEY_HEADER)).isEqualTo("key-1");
        assertThat(stub.bodyOf(stub.seen().get(stub.seen().size() - 1))).isEqualTo("{\"adminUserId\":\"a1\"}");
        client.refund("p1", Money.of(new BigDecimal("5.0"), "INR"), "dup", "a1", "key-2");
        assertThat(stub.bodyOf(stub.seen().get(stub.seen().size() - 1))).contains("\"amount\":{\"code\":\"INR\",\"value\":5.00}").contains("\"reason\":\"dup\"");
    }

    @Test
    void paymentRejectionsAreTranslated() {
        assertStatus(() -> payment(StubWebClient.always(Reply.status(HttpStatus.NOT_FOUND))).get("x"), HttpStatus.NOT_FOUND);
        assertStatus(() -> payment(StubWebClient.always(Reply.status(HttpStatus.CONFLICT))).reconcile("x"), HttpStatus.CONFLICT);
        assertStatus(() -> payment(StubWebClient.always(Reply.status(HttpStatus.FORBIDDEN))).reconcile("x"), HttpStatus.BAD_GATEWAY);
        assertStatus(() -> payment(StubWebClient.always(Reply.status(HttpStatus.UNPROCESSABLE_ENTITY))).reconcile("x"), HttpStatus.BAD_GATEWAY);
    }

    // ── Pricing ─────────────────────────────────────────────────────────────

    private static PricingServiceClient pricing(StubWebClient stub) {
        return new PricingServiceClient(stub.client(), StubWebClient.callers());
    }

    @Test
    void pricingActiveConfigIsReadOrEmptyOn404AndOutageIs503() {
        StubWebClient ok = StubWebClient.always(Reply.ok("{\"id\":\"f1\",\"active\":true,\"vehicleRates\":{\"AUTO\":{\"baseFare\":10.0}}}"));
        Optional<FareConfig> config = pricing(ok).findActive();
        assertThat(config).isPresent();
        assertThat(config.get().getVehicleRates().get("AUTO").baseFareValue()).isEqualByComparingTo("10.0");

        assertThat(pricing(StubWebClient.always(Reply.status(HttpStatus.NOT_FOUND))).findActive()).isEmpty();
        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.BAD_REQUEST))).findActive(), HttpStatus.BAD_REQUEST);
        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE))).findActive(), HttpStatus.SERVICE_UNAVAILABLE);
    }

    @Test
    void pricingCreateActivePostsRatesSurgeAndCreator() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"id\":\"f2\"}"));
        FareConfig input = new FareConfig();
        input.setVehicleRates(Map.of("AUTO", new FareConfig.VehicleRate()));
        input.setCreatedBy("admin-1");

        FareConfig created = pricing(stub).createActive(input);

        assertThat(created.getId()).isEqualTo("f2");
        assertThat(stub.last()).isEqualTo("POST /api/v1/internal/admin/fare-configs");
        assertThat(stub.bodyOf(stub.seen().get(0))).contains("\"createdBy\":\"admin-1\"").contains("\"AUTO\"");
    }
}
