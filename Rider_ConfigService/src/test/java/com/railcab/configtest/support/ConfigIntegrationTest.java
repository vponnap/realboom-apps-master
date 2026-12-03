package com.railcab.configtest.support;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.BeforeEach;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.config.ConfigServiceApplication;
import com.railcab.config.catalog.ConfigCatalogLoader;
import com.railcab.config.city.CityService;
import com.railcab.config.city.dto.CityRequests.CreateCityRequest;
import com.railcab.config.setting.ChangeModels.Actor;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;

/**
 * Base of the whole-application tests: the real application on a random port with H2 in place of PostgreSQL, the
 * small test catalog, no background jobs, and the doubles from {@link TestSupportConfiguration}. Every test class
 * that extends it shares one cached Spring context; {@link #resetState()} gives each test a clean database.
 */
@SpringBootTest(classes = ConfigServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {"spring.profiles.active=dev,test"})
@Import(TestSupportConfiguration.class)
public abstract class ConfigIntegrationTest {

    protected static final String JWT_SECRET = "test-secret-test-secret-test-secret-123456";
    protected static final String SERVICE_TOKEN = "test-service-token";

    @LocalServerPort
    protected int port;

    @Autowired
    protected JdbcTemplate jdbc;
    @Autowired
    protected ObjectMapper json;
    @Autowired
    protected MutableClock clock;
    @Autowired
    protected FakeChangeRequestGateway workflow;
    @Autowired
    protected RecordingEventPublisher events;
    @Autowired
    protected ConfigCatalogLoader catalogLoader;
    @Autowired
    protected CityService cities;

    private final HttpClient http = HttpClient.newHttpClient();

    protected static final Actor ADMIN = new Actor("admin-1", "admin-1-token");

    /** Empties every table, restores the clock, reloads the test catalog and creates cities BLR and DEL. */
    @BeforeEach
    protected void resetState() {
        for (String table : List.of("config_value_history", "config_value", "config_outbox", "config_city",
                "config_banner", "config_faq", "config_app_version")) {
            jdbc.update("delete from " + table);
        }
        if (jdbc.queryForObject("select count(*) from config_version_counter", Integer.class) == 0) {
            jdbc.update("insert into config_version_counter (id, current_version, updated_at) values (1, 0, current_timestamp)");
        }
        jdbc.update("update config_version_counter set current_version = 0");
        clock.set(TestSupportConfiguration.START);
        workflow.reset();
        events.reset();
        catalogLoader.load();
        cities.create(new CreateCityRequest("BLR", "Bengaluru", "Asia/Kolkata"), "seed");
        cities.create(new CreateCityRequest("DEL", "Delhi", "Asia/Kolkata"), "seed");
    }

    // ------------------------------------------------------------------ HTTP

    /** A response: status, parsed body (null when empty) and headers. */
    protected record Reply(int status, JsonNode body, java.net.http.HttpHeaders headers) {
        public JsonNode object() {
            return body == null ? null : body.get("responseObject");
        }
    }

    protected Reply call(String method, String path, Map<String, String> headers, String body) {
        try {
            HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                    .header("Content-Type", "application/json");
            headers.forEach(b::header);
            b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
            HttpResponse<String> r = http.send(b.build(), HttpResponse.BodyHandlers.ofString());
            JsonNode parsed = r.body() == null || r.body().isBlank() ? null : json.readTree(r.body());
            return new Reply(r.statusCode(), parsed, r.headers());
        } catch (Exception e) {
            throw new IllegalStateException(e);
        }
    }

    protected Reply admin(String method, String path, String requestObjectJson) {
        String body = requestObjectJson == null ? null : "{\"requestObject\":" + requestObjectJson + "}";
        return call(method, path, Map.of("Authorization", "Bearer " + userToken("admin-1")), body);
    }

    protected Reply internal(String method, String path, String rawBody) {
        return call(method, path, Map.of("X-Rider-Service-Token", SERVICE_TOKEN), rawBody);
    }

    protected Reply anonymous(String method, String path) {
        return call(method, path, Map.of(), null);
    }

    protected static String userToken(String userId) {
        return token(JWT_SECRET, userId, "USER");
    }

    protected static String serviceToken() {
        return token(JWT_SECRET, "rider-workflow-service", "SERVICE");
    }

    protected static String token(String secret, String subject, String role) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject(subject).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }
}
