package com.rider.admin.surge;

import com.rider.admin.integration.pricing.PricingServiceClient;
import com.rider.admin.integration.pricing.PricingZoneSurge;
import com.rider.admin.shared.dto.ResponseObject;
import com.rider.admin.shared.exception.riderException;
import com.rider.admin.shared.security.AuthContext;
import com.rider.admin.surge.controller.SurgeController;
import com.rider.admin.surge.model.SurgeHistory;
import com.rider.admin.surge.model.SurgeOverride;
import com.rider.admin.surge.model.SurgeOverrideRequest;
import com.rider.admin.surge.repository.SurgeRepository;
import com.rider.admin.surge.repository.document.DocumentSurgeRepository;
import com.rider.admin.surge.repository.pricing.PricingZoneSurgeStore;
import com.rider.admin.surge.service.SurgeService;
import com.rider.admin.shared.persistence.DocumentStore;
import com.rider.admin.testsupport.StubWebClient;
import com.rider.admin.testsupport.StubWebClient.Reply;
import jakarta.validation.Validation;
import jakarta.validation.Validator;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Admin zone surge goes through Rider_PricingService's internal zone-surge endpoints (zoneId = Pricing geo-zone id):
 * request shape, response mapping (same shape as before for the admin web), history kept here, errors and outage.
 */
class ZoneSurgeProxyTest {

    private static final Instant NOW = Instant.parse("2026-05-01T10:00:00Z");
    private static final String ONE = "{\"status\":true,\"object\":{\"zoneId\":\"z1\",\"zoneName\":\"Airport\","
            + "\"cityCode\":\"HYD\",\"multiplier\":1.8,\"expiresAt\":\"2026-05-01T11:00:00Z\",\"setBy\":\"admin-1\","
            + "\"active\":true,\"extra\":1}}";

    private static PricingServiceClient pricing(StubWebClient stub) {
        return new PricingServiceClient(stub.client(), StubWebClient.callers());
    }

    private static void assertStatus(Runnable call, HttpStatus expected) {
        assertThatThrownBy(call::run).isInstanceOfSatisfying(riderException.class,
                e -> assertThat(e.getHttpStatus()).isEqualTo(expected));
    }

    // ── Pricing client ──────────────────────────────────────────────────────

    @Test
    void listReadsTheEnvelope() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"status\":true,\"object\":[{\"zoneId\":\"z1\",\"multiplier\":2,"
                + "\"active\":true},{\"zoneId\":\"z2\",\"multiplier\":1.5,\"active\":true}]}"));

        List<PricingZoneSurge> surges = pricing(stub).listZoneSurges();

        assertThat(surges).extracting(PricingZoneSurge::zoneId).containsExactly("z1", "z2");
        assertThat(stub.last()).isEqualTo("GET /api/v1/internal/pricing/geo-zones/surge-overrides");
        assertThat(pricing(StubWebClient.always(Reply.ok("{\"status\":true}"))).listZoneSurges()).isEmpty();
    }

    @Test
    void setPutsMultiplierExpiryAndSetter() {
        StubWebClient stub = StubWebClient.always(Reply.ok(ONE));

        PricingZoneSurge saved = pricing(stub).setZoneSurge("z1", new BigDecimal("1.8"), Instant.parse("2026-05-01T11:00:00Z"), "admin-1");

        assertThat(saved.multiplier()).isEqualByComparingTo("1.8");
        assertThat(saved.expiresAt()).isEqualTo(Instant.parse("2026-05-01T11:00:00Z"));
        assertThat(stub.last()).isEqualTo("PUT /api/v1/internal/pricing/geo-zones/z1/surge-override");
        assertThat(stub.bodyOf(stub.seen().get(0))).contains("\"multiplier\":1.8")
                .contains("\"expiresAt\":\"2026-05-01T11:00:00Z\"").contains("\"setBy\":\"admin-1\"");
        assertThat(pricing(StubWebClient.always(Reply.ok(""))).setZoneSurge("z1", BigDecimal.ONE, null, null)).isNull();
    }

    @Test
    void clearDeletesTheZonesSurge() {
        StubWebClient stub = StubWebClient.always(Reply.ok("{\"status\":true,\"object\":{\"zoneId\":\"z1\",\"active\":false}}"));

        pricing(stub).clearZoneSurge("z1");

        assertThat(stub.seen().get(0).method()).isEqualTo(HttpMethod.DELETE);
        assertThat(stub.last()).isEqualTo("DELETE /api/v1/internal/pricing/geo-zones/z1/surge-override");
    }

    @Test
    void writesAreNotRetriedAndErrorsKeepTheirMeaning() {
        StubWebClient down = StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE));
        assertStatus(() -> pricing(down).setZoneSurge("z1", BigDecimal.ONE, null, null), HttpStatus.SERVICE_UNAVAILABLE);
        assertThat(down.seen()).hasSize(1);

        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE))).listZoneSurges(),
                HttpStatus.SERVICE_UNAVAILABLE);
        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.SERVICE_UNAVAILABLE))).clearZoneSurge("z1"),
                HttpStatus.SERVICE_UNAVAILABLE);
        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.NOT_FOUND))).clearZoneSurge("zz"),
                HttpStatus.NOT_FOUND);
        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.BAD_REQUEST))).setZoneSurge("z1", BigDecimal.TEN, null, null),
                HttpStatus.BAD_REQUEST);
        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.FORBIDDEN))).setZoneSurge("s", BigDecimal.ONE, null, null),
                HttpStatus.FORBIDDEN);
        assertStatus(() -> pricing(StubWebClient.always(Reply.status(HttpStatus.UNAUTHORIZED))).listZoneSurges(),
                HttpStatus.BAD_GATEWAY);
    }

    // ── store adapter ───────────────────────────────────────────────────────

    @Test
    void storeMapsPricingZonesToTheSameOverrideShape() {
        PricingZoneSurgeStore store = new PricingZoneSurgeStore(pricing(StubWebClient.routed(r ->
                r.method() == HttpMethod.GET
                        ? Reply.ok("{\"status\":true,\"object\":[{\"zoneId\":\"z1\",\"zoneName\":\"Airport\",\"cityCode\":\"HYD\","
                        + "\"multiplier\":2,\"setBy\":\"a\",\"active\":true},{\"zoneId\":\"z2\",\"active\":false}]}")
                        : Reply.ok(ONE))));

        List<SurgeOverride> list = store.findActive();
        assertThat(list.get(0).getId()).isEqualTo("z1");
        assertThat(list.get(0).getZoneId()).isEqualTo("z1");
        assertThat(list.get(0).getMultiplier()).isEqualTo(2.0);
        assertThat(list.get(0).isActive()).isTrue();
        assertThat(list.get(0).getZoneName()).isEqualTo("Airport");
        assertThat(list.get(0).getCityCode()).isEqualTo("HYD");
        assertThat(list.get(1).getMultiplier()).isZero();

        SurgeOverride set = store.set("z1", 1.8, null, "admin-1");
        assertThat(set.getMultiplier()).isEqualTo(1.8);
        assertThat(set.getSetBy()).isEqualTo("admin-1");
        store.clear("z1");
    }

    @Test
    void storeReportsTheRequestWhenPricingAnswersWithoutABody() {
        PricingZoneSurgeStore store = new PricingZoneSurgeStore(pricing(StubWebClient.always(Reply.ok(""))));

        SurgeOverride set = store.set("z9", 1.5, NOW, "me");

        assertThat(set.getZoneId()).isEqualTo("z9");
        assertThat(set.getMultiplier()).isEqualTo(1.5);
        assertThat(set.getExpiresAt()).isEqualTo(NOW);
        assertThat(set.isActive()).isTrue();
    }

    // ── service: Pricing first, then history ────────────────────────────────

    private static PricingZoneSurgeStore storeMock() {
        return mock(PricingZoneSurgeStore.class);
    }

    @Test
    void settingRecordsHistoryWithTheAdminAndTheClock() {
        PricingZoneSurgeStore store = storeMock();
        SurgeRepository history = mock(SurgeRepository.class);
        SurgeOverride saved = new SurgeOverride();
        when(store.set("z1", 1.8, NOW, "admin-1")).thenReturn(saved);
        SurgeService service = new SurgeService(store, history, Clock.fixed(NOW, ZoneOffset.UTC));

        assertThat(service.setOverride("z1", 1.8, NOW, new AuthContext("admin-1", "ADMIN"))).isSameAs(saved);

        ArgumentCaptor<SurgeHistory> entry = ArgumentCaptor.forClass(SurgeHistory.class);
        verify(history).saveHistory(entry.capture());
        assertThat(entry.getValue().getZoneId()).isEqualTo("z1");
        assertThat(entry.getValue().getSurgeMultiplier()).isEqualTo(1.8);
        assertThat(entry.getValue().getRecordedAt()).isEqualTo(NOW);
    }

    @Test
    void removingRecordsOneAndListingAndHistoryDelegate() {
        PricingZoneSurgeStore store = storeMock();
        SurgeRepository history = mock(SurgeRepository.class);
        when(store.findActive()).thenReturn(List.of(new SurgeOverride()));
        when(history.findHistoryByZone("z1")).thenReturn(List.of(new SurgeHistory()));
        SurgeService service = new SurgeService(store, history, Clock.fixed(NOW, ZoneOffset.UTC));

        service.removeOverride("z1");
        verify(store).clear("z1");
        ArgumentCaptor<SurgeHistory> entry = ArgumentCaptor.forClass(SurgeHistory.class);
        verify(history).saveHistory(entry.capture());
        assertThat(entry.getValue().getSurgeMultiplier()).isEqualTo(SurgeConstants.CLEARED_MULTIPLIER);

        assertThat(service.getOverrides()).hasSize(1);
        assertThat(service.getHistory("z1")).hasSize(1);
    }

    @Test
    void pricingOutageFailsTheChangeAndWritesNoHistory() {
        PricingZoneSurgeStore store = storeMock();
        SurgeRepository history = mock(SurgeRepository.class);
        when(store.set(any(), org.mockito.ArgumentMatchers.anyDouble(), any(), any()))
                .thenThrow(new riderException("PricingService is temporarily unavailable", HttpStatus.SERVICE_UNAVAILABLE));
        SurgeService service = new SurgeService(store, history, Clock.fixed(NOW, ZoneOffset.UTC));

        assertStatus(() -> service.setOverride("z1", 2.0, null, null), HttpStatus.SERVICE_UNAVAILABLE);
        verify(history, never()).saveHistory(any());
    }

    @Test
    void historyFailureDoesNotUndoALiveChange() {
        PricingZoneSurgeStore store = storeMock();
        SurgeRepository history = mock(SurgeRepository.class);
        when(history.saveHistory(any())).thenThrow(new IllegalStateException("store down"));
        SurgeService service = new SurgeService(store, history, Clock.fixed(NOW, ZoneOffset.UTC));

        service.setOverride("z1", 2.0, null, null);
        verify(store).set("z1", 2.0, null, null);
    }

    @Test
    void documentHistoryRepositoryDelegatesToTheStore() {
        DocumentStore docs = mock(DocumentStore.class);
        SurgeHistory h = new SurgeHistory();
        when(docs.save(h)).thenReturn(h);
        DocumentSurgeRepository repo = new DocumentSurgeRepository(docs);

        assertThat(repo.saveHistory(h)).isSameAs(h);
        repo.findHistoryByZone("z1");
        verify(docs).find(org.mockito.ArgumentMatchers.eq(SurgeHistory.class), any());
    }

    // ── controller ──────────────────────────────────────────────────────────

    @Test
    void controllerKeepsTheResponseShapes() {
        SurgeService service = mock(SurgeService.class);
        SurgeController controller = new SurgeController(service);
        SurgeOverride o = new SurgeOverride();
        o.setZoneId("z1");
        when(service.getOverrides()).thenReturn(List.of(o));
        AuthContext auth = new AuthContext("admin-1", "ADMIN");
        when(service.setOverride("z1", 1.5, NOW, auth)).thenReturn(o);

        ResponseEntity<ResponseObject> list = controller.getOverrides();
        assertThat(list.getBody().getData()).isEqualTo(List.of(o));
        assertThat(controller.setOverride("z1", new SurgeOverrideRequest(1.5, NOW), auth).getBody().getData()).isSameAs(o);
        ResponseEntity<ResponseObject> removed = controller.removeOverride("z1");
        assertThat(removed.getBody().getMessage()).isEqualTo(SurgeConstants.OVERRIDE_REMOVED_MESSAGE);
        verify(service).removeOverride("z1");
        controller.getHistory("z1");
        verify(service).getHistory("z1");
    }

    @Test
    void overrideBodyIsValidated() {
        Validator validator = Validation.buildDefaultValidatorFactory().getValidator();

        assertThat(validator.validate(new SurgeOverrideRequest(1.5, null))).isEmpty();
        assertThat(validator.validate(new SurgeOverrideRequest(null, null))).hasSize(1);
        assertThat(validator.validate(new SurgeOverrideRequest(0.5, null))).hasSize(1);
        assertThat(validator.validate(new SurgeOverrideRequest(10.5, null))).hasSize(1);
    }
}
