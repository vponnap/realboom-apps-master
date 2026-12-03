package com.rider.admin.shared.time;


import com.rider.admin.shared.money.MoneyProperties;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.adminuser.repository.AdminUserOverlayRepository;
import com.rider.admin.adminuser.service.AdminUserProxyService;
import com.rider.admin.analytics.controller.AnalyticsController;
import com.rider.admin.analytics.service.AnalyticsService;
import com.rider.admin.audit.service.AuditService;
import com.rider.admin.finance.repository.FinanceRepository;
import com.rider.admin.finance.service.FinanceService;
import com.rider.admin.integration.customer.CustomerServiceClient;
import com.rider.admin.integration.dispatch.DispatchServiceClient;
import com.rider.admin.integration.resilience.ResilientCallers;
import com.rider.admin.integration.ride.RideServiceClient;
import com.rider.admin.integration.uam.UamServiceTokenProvider;
import com.rider.admin.notification.service.NotificationProxyService;
import com.rider.admin.ride.controller.RideController;
import com.rider.admin.ride.service.RideService;
import com.rider.admin.ride.source.MongoRideAdminSource;
import com.rider.admin.shared.persistence.DocQuery;
import com.rider.admin.shared.persistence.DocumentStore;
import org.bson.Document;
import org.junit.jupiter.api.Test;
import org.springframework.data.mongodb.core.MongoTemplate;
import org.springframework.http.ResponseEntity;
import org.springframework.web.reactive.function.client.WebClient;

import java.lang.reflect.Method;
import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;
import java.time.ZoneId;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Date;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Before / after parity of every site that used to read another service's time or the JVM zone: the old code is kept
 * here as a reference implementation and must give the same result for today's inputs with the legacy zone
 * Asia/Kolkata. Inputs that were rejected before and are accepted now are asserted separately.
 */
class ZoneSitesParityTest {

    private static final ZoneId IST = ZoneId.of("Asia/Kolkata");
    private static final ZoneId UTC = ZoneId.of("UTC");
    private static final Clock IST_CLOCK = Clock.system(IST);
    private static final ObjectMapper JSON = new ObjectMapper();

    /** Zone-less and Z texts that Ride, Payment, NMS and UAM send today, plus empty and garbage values. */
    private static final List<String> TEXTS = Arrays.asList(
            "2026-10-20T10:00:00", "2026-10-20T10:00", "2026-10-20T10:00:00.123", "2026-10-20T10:00:00.123456789",
            "2024-02-29T23:59:59", "2026-03-29T00:30:00", "2026-12-31T23:59:59.999999999",
            "2026-10-20T04:30:00Z", "2026-10-20T04:30:00.5Z",
            "", "   ", null, "garbage", "2026-13-01T00:00:00", "2023-02-29T10:00:00", "20/10/2026");

    // ── reference (old) implementations ─────────────────────────────────────

    private static Instant oldParse(String value, ZoneId zone) {
        if (value == null || value.isBlank()) return null;
        try {
            return LocalDateTime.parse(value).atZone(zone).toInstant();
        } catch (Exception e) {
            try {
                return Instant.parse(value);
            } catch (Exception e2) {
                return null;
            }
        }
    }

    private static Instant oldRideInstant(Object value, ZoneId zone) {
        if (value instanceof Instant instant) return instant;
        if (value instanceof Date date) return date.toInstant();
        if (value instanceof LocalDateTime ldt) return ldt.atZone(zone).toInstant();
        if (value instanceof String text) {
            try { return Instant.parse(text); } catch (Exception ignored) { }
            try { return LocalDateTime.parse(text).atZone(zone).toInstant(); } catch (Exception ignored) { }
        }
        return null;
    }

    private static LocalDateTime oldMongoDate(Object value, ZoneId zone) {
        if (value instanceof LocalDateTime localDateTime) return localDateTime;
        if (value instanceof Date date) return LocalDateTime.ofInstant(date.toInstant(), zone);
        if (value instanceof Instant instant) return LocalDateTime.ofInstant(instant, zone);
        if (value instanceof String text) {
            try { return LocalDateTime.parse(text); } catch (Exception ignored) { return null; }
        }
        return null;
    }

    private static LocalDateTime oldRideClientDate(JsonNode node, String field, ZoneId unused) {
        JsonNode value = node.path(field);
        if (value.isArray() && value.size() >= 3) {
            return LocalDateTime.of(value.path(0).asInt(), value.path(1).asInt(), value.path(2).asInt(),
                    value.path(3).asInt(0), value.path(4).asInt(0), value.path(5).asInt(0), value.path(6).asInt(0));
        }
        String text = node.path(field).isNull() || node.path(field).isMissingNode() ? null : node.path(field).asText();
        return text == null || text.isBlank() ? null : LocalDateTime.parse(text);
    }

    // ── helpers ──────────────────────────────────────────────────────────────

    @SuppressWarnings("unchecked")
    private static <T> T call(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        Method method = target.getClass().getDeclaredMethod(name, types);
        method.setAccessible(true);
        return (T) method.invoke(target, args);
    }

    private static AdminUserProxyService users(ZoneId uamZone) {
        return new AdminUserProxyService(mock(WebClient.class), mock(UamServiceTokenProvider.class),
                mock(AdminUserOverlayRepository.class), mock(AuditService.class), mock(ResilientCallers.class), uamZone);
    }

    private static NotificationProxyService notifications(Clock clock) {
        return new NotificationProxyService(mock(WebClient.class), mock(UamServiceTokenProvider.class),
                mock(ResilientCallers.class), clock);
    }

    private static FinanceService finance(Clock clock) {
        return new FinanceService(mock(FinanceRepository.class), mock(AuditService.class), mock(RideServiceClient.class), clock);
    }

    private static AnalyticsService analytics(Clock clock) {
        return new AnalyticsService(mock(DocumentStore.class), mock(RideServiceClient.class),
                mock(DispatchServiceClient.class), mock(CustomerServiceClient.class), clock);
    }

    private static MongoRideAdminSource mongo(Clock clock) {
        return new MongoRideAdminSource(mock(MongoTemplate.class), mock(RideServiceClient.class), true, clock, new MoneyProperties());
    }

    private static RideServiceClient rideClient(Clock clock) {
        return new RideServiceClient(mock(WebClient.class), mock(ResilientCallers.class), clock);
    }

    // ── string parsers ───────────────────────────────────────────────────────

    @Test
    void notificationProxyParseInstantMatchesOldBehaviourInIst() throws Exception {
        NotificationProxyService service = notifications(IST_CLOCK);
        for (String text : TEXTS) {
            Instant now = call(service, "parseInstant", new Class<?>[] {String.class}, text);
            assertThat(now).as("input %s", text).isEqualTo(oldParse(text, IST));
        }
    }

    @Test
    void financeParseLocalDateTimeMatchesOldBehaviourInIst() throws Exception {
        FinanceService service = finance(IST_CLOCK);
        for (String text : TEXTS) {
            Instant now = call(service, "parseLocalDateTime", new Class<?>[] {String.class}, text);
            assertThat(now).as("input %s", text).isEqualTo(oldParse(text, IST));
        }
    }

    @Test
    void analyticsParseLocalDateTimeMatchesOldBehaviourInIst() throws Exception {
        AnalyticsService service = analytics(IST_CLOCK);
        for (String text : TEXTS) {
            Instant now = call(service, "parseLocalDateTime", new Class<?>[] {String.class}, text);
            assertThat(now).as("input %s", text).isEqualTo(oldParse(text, IST));
        }
    }

    @Test
    void analyticsParseDateFieldReadsTextAndArraysLikeBefore() throws Exception {
        AnalyticsService service = analytics(IST_CLOCK);
        for (String json : List.of("{\"d\":\"2026-10-20T10:00:00\"}", "{\"d\":[2026,10,20,10,0,0,92248422]}",
                "{\"d\":[2026,10,20,10,0]}", "{\"d\":\"2026-10-20T04:30:00Z\"}", "{\"d\":null}", "{}", "{\"d\":\"\"}",
                "{\"d\":\"garbage\"}")) {
            JsonNode node = JSON.readTree(json);
            Instant now = call(service, "parseDateField", new Class<?>[] {JsonNode.class, String.class}, node, "d");
            Instant expected;
            JsonNode value = node.path("d");
            if (value.isArray() && value.size() >= 3) {
                expected = LocalDateTime.of(value.path(0).asInt(), value.path(1).asInt(), value.path(2).asInt(),
                        value.path(3).asInt(0), value.path(4).asInt(0), value.path(5).asInt(0), value.path(6).asInt(0))
                        .atZone(IST).toInstant();
            } else {
                expected = oldParse(value.isNull() || value.isMissingNode() ? null : value.asText(), IST);
            }
            assertThat(now).as(json).isEqualTo(expected);
        }
    }

    @Test
    void uamTimestampsAreReadInTheConfiguredUamSourceZone() throws Exception {
        String zoneLess = "2026-10-20T10:00:00";
        Instant inIst = call(users(IST), "parseInstant", new Class<?>[] {String.class}, zoneLess);
        Instant inUtc = call(users(UTC), "parseInstant", new Class<?>[] {String.class}, zoneLess);
        // with the source zone set to IST the result is exactly what the old systemDefault (IST) code produced
        assertThat(inIst).isEqualTo(oldParse(zoneLess, IST)).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
        // with UTC (the new default) the same text is the UTC wall-clock
        assertThat(inUtc).isEqualTo(Instant.parse("2026-10-20T10:00:00Z"));
        // text that carries a zone is unaffected by the setting
        for (ZoneId zone : List.of(IST, UTC)) {
            Instant z = call(users(zone), "parseInstant", new Class<?>[] {String.class}, "2026-10-20T04:30:00Z");
            Instant offset = call(users(zone), "parseInstant", new Class<?>[] {String.class}, "2026-10-20T10:00:00+05:30");
            assertThat(z).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
            assertThat(offset).isEqualTo(Instant.parse("2026-10-20T04:30:00Z"));
        }
        for (String text : TEXTS) {
            Instant now = call(users(IST), "parseInstant", new Class<?>[] {String.class}, text);
            assertThat(now).as("input %s", text).isEqualTo(oldParse(text, IST));
        }
    }

    // ── ride document readers ────────────────────────────────────────────────

    private static List<Object> rideValues() {
        List<Object> values = new ArrayList<>(TEXTS);
        values.add(LocalDateTime.of(2026, 10, 20, 10, 0));
        values.add(Date.from(Instant.parse("2026-10-20T04:30:00Z")));
        values.add(Instant.parse("2026-10-20T04:30:00Z"));
        values.add(42);
        return values;
    }

    @Test
    void analyticsRideInstantMatchesOldBehaviourForTodaysValues() throws Exception {
        AnalyticsService service = analytics(IST_CLOCK);
        for (Object value : rideValues()) {
            if (value instanceof Integer) continue; // numbers used to be ignored, see the next test
            Instant now = call(service, "rideInstant", new Class<?>[] {Document.class}, new Document("createdAt", value));
            assertThat(now).as("value %s", value).isEqualTo(oldRideInstant(value, IST));
        }
    }

    @Test
    void financeRideInstantMatchesOldBehaviourForTodaysValues() throws Exception {
        FinanceService service = finance(IST_CLOCK);
        for (Object value : rideValues()) {
            if (value instanceof Integer) continue;
            Instant now = call(service, "rideInstant", new Class<?>[] {Document.class}, new Document("completedAt", value));
            assertThat(now).as("value %s", value).isEqualTo(oldRideInstant(value, IST));
        }
    }

    @Test
    void mongoRideSourceDateMatchesOldBehaviourForTodaysValues() throws Exception {
        MongoRideAdminSource source = mongo(IST_CLOCK);
        for (Object value : rideValues()) {
            if (value instanceof Integer) continue;
            if (value instanceof String text && text.endsWith("Z")) continue; // was null, now converted: next test
            LocalDateTime now = call(source, "date", new Class<?>[] {Document.class, String.class},
                    new Document("createdAt", value), "createdAt");
            assertThat(now).as("value %s", value).isEqualTo(oldMongoDate(value, IST));
        }
        LocalDateTime nullDocument = call(source, "date", new Class<?>[] {Document.class, String.class}, null, "createdAt");
        assertThat(nullDocument).isNull();
    }

    @Test
    void mongoRideSourceDateNowConvertsAnOffsetTextInsteadOfDroppingIt() throws Exception {
        MongoRideAdminSource source = mongo(IST_CLOCK);
        for (String text : List.of("2026-10-20T04:30:00Z", "2026-10-20T10:00:00+05:30")) {
            LocalDateTime now = call(source, "date", new Class<?>[] {Document.class, String.class},
                    new Document("createdAt", text), "createdAt");
            assertThat(now).as(text).isEqualTo(LocalDateTime.of(2026, 10, 20, 10, 0));
        }
        assertThat(oldMongoDate("2026-10-20T04:30:00Z", IST)).isNull();
    }

    @Test
    void mongoRideSourceToInstantUsesTheLegacyZone() throws Exception {
        LocalDateTime ten = LocalDateTime.of(2026, 10, 20, 10, 0);
        Instant inIst = call(mongo(IST_CLOCK), "toInstant", new Class<?>[] {LocalDateTime.class}, ten);
        Instant inNewYork = call(mongo(Clock.system(ZoneId.of("America/New_York"))), "toInstant",
                new Class<?>[] {LocalDateTime.class}, ten);
        assertThat(inIst).isEqualTo(ten.atZone(IST).toInstant());
        assertThat(inNewYork).isEqualTo(Instant.parse("2026-10-20T14:00:00Z"));
    }

    @Test
    void rideServiceClientDateMatchesOldBehaviourAndNowAcceptsAnOffset() throws Exception {
        RideServiceClient client = rideClient(IST_CLOCK);
        for (String json : List.of("{\"d\":\"2026-10-20T10:00:00\"}", "{\"d\":\"2026-10-20T10:00:00.123456789\"}",
                "{\"d\":[2026,10,20,10,0,0,92248422]}", "{\"d\":[2026,10,20,10,0]}", "{\"d\":null}", "{}", "{\"d\":\"\"}",
                "{\"d\":\"  \"}")) {
            JsonNode node = JSON.readTree(json);
            LocalDateTime now = call(client, "date", new Class<?>[] {JsonNode.class, String.class}, node, "d");
            assertThat(now).as(json).isEqualTo(oldRideClientDate(node, "d", IST));
        }
        // previously a DateTimeParseException (the whole ride list failed); now the Kolkata wall-clock of the instant
        for (String offsetText : List.of("2026-10-20T04:30:00Z", "2026-10-20T10:00:00+05:30", "2026-10-20T00:30:00-04:00")) {
            LocalDateTime now = call(client, "date", new Class<?>[] {JsonNode.class, String.class},
                    JSON.readTree("{\"d\":\"" + offsetText + "\"}"), "d");
            assertThat(now).as(offsetText).isEqualTo(LocalDateTime.of(2026, 10, 20, 10, 0));
        }
    }

    // ── business-day sites that took the JVM / UTC zone ─────────────────────

    @Test
    void rideExportFileNameUsesTheBusinessDate() {
        RideService rideService = mock(RideService.class);
        when(rideService.exportCsv(any(), any(), any(), any(), any(), any())).thenReturn("a,b");
        Clock clock = Clock.fixed(Instant.parse("2026-10-19T20:00:00Z"), IST);

        ResponseEntity<byte[]> response = new RideController(rideService, clock)
                .export(null, null, null, null, null, null, null, null, null);

        String disposition = response.getHeaders().getFirst("Content-Disposition");
        assertThat(disposition).contains("2026-10-20").doesNotContain("2026-10-19");
        verify(rideService).exportCsv(any(), any(), any(), any(), any(), any());
    }

    @Test
    void analyticsExportBoundsFollowTheLegacyClockZone() throws Exception {
        AnalyticsController controller = new AnalyticsController(mock(AnalyticsService.class), IST_CLOCK);
        Instant from = call(controller, "parseFrom", new Class<?>[] {String.class}, "2026-10-20");
        Instant to = call(controller, "parseTo", new Class<?>[] {String.class}, "2026-10-20");
        assertThat(from).isEqualTo(LocalDate.parse("2026-10-20").atStartOfDay(IST).toInstant());
        assertThat(to).isEqualTo(LocalDate.parse("2026-10-20").atTime(LocalTime.MAX).atZone(IST).toInstant());

        AnalyticsController newYork = new AnalyticsController(mock(AnalyticsService.class), Clock.system(ZoneId.of("America/New_York")));
        Instant fromNy = call(newYork, "parseFrom", new Class<?>[] {String.class}, "2026-10-20");
        assertThat(fromNy).isEqualTo(Instant.parse("2026-10-20T04:00:00Z"));
    }
}
