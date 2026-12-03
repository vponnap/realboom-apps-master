package com.railcab.wallet;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.wallet.domain.port.EventPublisher;
import com.railcab.wallet.domain.port.FloatNotifier;
import com.railcab.wallet.domain.port.UserDirectory;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.zonky.test.db.postgres.embedded.EmbeddedPostgres;
import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.when;

/**
 * Base of every Spring test. All subclasses share ONE application context (identical configuration, mocks and
 * properties) and ONE embedded PostgreSQL started once per JVM, so the machine only ever runs one of each. The
 * ledger is append-only, so tests never clean up: each test uses fresh user ids instead.
 */
@SpringBootTest(classes = WalletServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.profiles.active=test"})
@Import(AbstractWalletIntegrationTest.TestClockConfig.class)
public abstract class AbstractWalletIntegrationTest {

    protected static final String SECRET = "test-secret-test-secret-test-secret-123456";
    protected static final String SERVICE_TOKEN = "test-service-token";
    protected static final String BASE = "/api/v1/wallet";
    protected static final Instant START = Instant.parse("2026-10-01T08:00:00Z");

    private static final EmbeddedPostgres POSTGRES = startPostgres();

    @TestConfiguration(proxyBeanMethods = false)
    public static class TestClockConfig {
        @Bean
        @Primary
        public MutableClock testClock() {
            return new MutableClock(START);
        }
    }

    @DynamicPropertySource
    static void database(DynamicPropertyRegistry registry) {
        registry.add("spring.datasource.url", () -> POSTGRES.getJdbcUrl("postgres", "postgres"));
        registry.add("spring.datasource.username", () -> "postgres");
        registry.add("spring.datasource.password", () -> "");
        registry.add("spring.datasource.driver-class-name", () -> "org.postgresql.Driver");
    }

    private static EmbeddedPostgres startPostgres() {
        try {
            EmbeddedPostgres pg = EmbeddedPostgres.builder().start();
            Runtime.getRuntime().addShutdownHook(new Thread(() -> {
                try {
                    pg.close();
                } catch (IOException ignored) {
                    // the JVM is going away anyway
                }
            }));
            return pg;
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    @MockitoBean
    protected UserDirectory directory;
    @MockitoBean
    protected EventPublisher eventPublisher;
    @MockitoBean
    protected FloatNotifier floatNotifier;
    /** The approval process (Rider_WorkflowService change requests); payout tests answer for it. */
    @MockitoBean
    protected com.railcab.wallet.domain.port.ApprovalWorkflow approvalWorkflow;

    @LocalServerPort
    protected int port;
    @Autowired
    protected ObjectMapper mapper;
    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected MutableClock clock;

    protected final HttpClient http = HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(10)).build();

    @BeforeEach
    void defaultDirectory() {
        when(directory.exists(anyString())).thenReturn(true);
        when(directory.lookup(anyString(), anyInt())).thenReturn(List.of());
    }

    // ---------------------------------------------------------------- identities

    protected static String newUser(String prefix) {
        return prefix + "-" + UUID.randomUUID().toString().substring(0, 12);
    }

    protected static String token(String userId, List<String> apps, String... roles) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        var builder = Jwts.builder().subject(userId).claim("roles", List.of(roles))
                .expiration(new Date(System.currentTimeMillis() + 600_000));
        if (apps != null) {
            builder.claim("apps", apps);
        }
        return builder.signWith(key).compact();
    }

    protected static String customerToken(String userId) {
        return token(userId, List.of("MATRIMONY", "BESTRIDE"), "CUSTOMER");
    }

    protected static String agentToken(String userId) {
        return token(userId, List.of("MATRIMONY", "BESTRIDE"), "AGENT");
    }

    protected static String adminToken() {
        return token("admin-1", null, "ADMIN");
    }

    protected static Map<String, String> bearer(String token) {
        return Map.of("Authorization", "Bearer " + token);
    }

    protected static Map<String, String> bearer(String token, String idempotencyKey) {
        return Map.of("Authorization", "Bearer " + token, "Idempotency-Key", idempotencyKey);
    }

    protected static Map<String, String> service() {
        return Map.of("X-Rider-Service-Token", SERVICE_TOKEN, "X-Rider-Service-Name", "test-app");
    }

    protected static Map<String, String> service(String idempotencyKey) {
        Map<String, String> headers = new HashMap<>(service());
        headers.put("Idempotency-Key", idempotencyKey);
        return headers;
    }

    /** Adds the organization header the strict credit endpoints require. */
    protected static Map<String, String> inTenant(Map<String, String> headers, String tenant) {
        Map<String, String> copy = new HashMap<>(headers);
        copy.put("X-Tenant-Id", tenant);
        return copy;
    }

    protected static Map<String, String> inDefaultTenant(Map<String, String> headers) {
        return inTenant(headers, "default");
    }

    protected static String key() {
        return "key-" + UUID.randomUUID();
    }

    // ---------------------------------------------------------------- HTTP

    protected HttpResponse<String> call(String method, String path, Map<String, String> headers, Object body) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .timeout(Duration.ofSeconds(60)).header("Content-Type", "application/json");
            headers.forEach(b::header);
            String json = body == null ? null : body instanceof String s ? s : mapper.writeValueAsString(body);
            b.method(method, json == null ? HttpRequest.BodyPublishers.noBody()
                    : HttpRequest.BodyPublishers.ofString(json));
            return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    protected JsonNode json(HttpResponse<String> response) {
        try {
            // Amounts are JSON numbers with the currency's decimals ("value": 100.00). Read them as BigDecimal WITHOUT Jackson 2.15+'s
            // default JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES, which turned 100.00 into 1E+2 and 0.00 into 0 in the test
            // only: the service itself writes 100.00.
            return mapper.reader().with(com.fasterxml.jackson.databind.DeserializationFeature.USE_BIG_DECIMAL_FOR_FLOATS)
                    .without(com.fasterxml.jackson.databind.cfg.JsonNodeFeature.STRIP_TRAILING_BIGDECIMAL_ZEROES)
                    .readTree(response.body());
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** @return the responseObject of a 200 response (fails with the body otherwise) */
    protected JsonNode ok(HttpResponse<String> response) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(200);
        JsonNode body = json(response);
        assertThat(body.get("success").asBoolean()).isTrue();
        return body.get("responseObject");
    }

    /** Asserts an error envelope with the status and contract error code. */
    protected JsonNode error(HttpResponse<String> response, int status, String errorCode) {
        assertThat(response.statusCode()).as(response.body()).isEqualTo(status);
        JsonNode body = json(response);
        assertThat(body.get("success").asBoolean()).isFalse();
        assertThat(body.get("errorCode").asText()).as(response.body()).isEqualTo(errorCode);
        return body;
    }

    // ---------------------------------------------------------------- business helpers

    protected JsonNode topUp(String agentUserId, String amount) {
        return ok(call("POST", BASE + "/admin/agents/" + agentUserId + "/float-topups", bearer(adminToken(), key()),
                Map.of("amount", amount, "appCode", "MATRIMONY", "reason", "prepaid")));
    }

    protected HttpResponse<String> load(String agentUserId, String customerUserId, String amount) {
        return call("POST", BASE + "/agent/loads", bearer(agentToken(agentUserId), key()),
                Map.of("customerUserId", customerUserId, "amount", amount, "appCode", "MATRIMONY"));
    }

    protected JsonNode grant(String userId, String appCode, String amount) {
        return ok(call("POST", BASE + "/admin/grants", bearer(adminToken(), key()),
                Map.of("userId", userId, "amount", amount, "appCode", appCode, "reason", "test grant")));
    }

    protected HttpResponse<String> consume(String userId, String amount, String idempotencyKey) {
        return call("POST", BASE + "/internal/consume", service(idempotencyKey), Map.of("userId", userId,
                "appCode", "BESTRIDE", "amount", amount, "referenceType", "RIDE", "referenceId", "ride-1"));
    }

    protected JsonNode wallet(String userId) {
        return ok(call("GET", BASE + "/me", bearer(customerToken(userId)), null));
    }

    protected JsonNode journal(String journalId) {
        return ok(call("GET", BASE + "/admin/journals/" + journalId, bearer(adminToken()), null));
    }
}
