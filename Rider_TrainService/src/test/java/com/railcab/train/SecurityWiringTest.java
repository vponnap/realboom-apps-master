package com.railcab.train;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;

import javax.crypto.SecretKey;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Starts the real server on a random port and checks the security rules over HTTP: guests may search,
 * everything else needs a UAM bearer token, the signed IRCTC endpoints refuse unsigned calls, and a token
 * signed with the wrong secret is rejected. Role checks are intentionally absent here (the gateway
 * enforces privileges), so any valid token reaches the controller.
 */
@SpringBootTest(classes = TrainServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.profiles.active=dev,test",
                "spring.datasource.url=jdbc:h2:mem:train_sec;MODE=PostgreSQL;DATABASE_TO_LOWER=TRUE;DEFAULT_NULL_ORDERING=HIGH;DB_CLOSE_DELAY=-1",
                "spring.datasource.driver-class-name=org.h2.Driver",
                "spring.datasource.username=sa",
                "spring.datasource.password=",
                "spring.jpa.hibernate.ddl-auto=create-drop",
                "spring.flyway.enabled=false",
                "railcab.train.persistence.type=postgres",
                "railcab.train.reconciliation.enabled=false",
        "railcab.train.report-jobs.enabled=false",
                "railcab.train.auth.jwt-secret=test-secret-test-secret-test-secret-123456",
                "management.tracing.enabled=false",
                "management.otlp.metrics.export.enabled=false",
                "management.opentelemetry.tracing.export.otlp.enabled=false"
        })
class SecurityWiringTest {
    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    @LocalServerPort
    private int port;

    private final HttpClient http = HttpClient.newHttpClient();

    private int status(String method, String path, String bearer, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (bearer != null) {
            b.header("Authorization", "Bearer " + bearer);
        }
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString()).statusCode();
    }

    private static String token(String secret, String userId) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject(userId).claim("roles", List.of("USER"))
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    @Test
    void guestsCanSearchButNothingElseIsOpen() throws Exception {
        assertThat(status("GET", "/api/v1/train/search/stations?q=MUM", null, null)).isEqualTo(200);

        assertThat(status("GET", "/api/v1/train/bookings", null, null)).isEqualTo(401);
        assertThat(status("GET", "/api/v1/train/admin/bookings", null, null)).isEqualTo(401);
        assertThat(status("GET", "/api/v1/train/admin/reconciliation/status", null, null)).isEqualTo(401);
        assertThat(status("POST", "/api/v1/train/bookings/initiate", null, "{}")).isEqualTo(401);
        assertThat(status("GET", "/api/v1/train/irctc-accounts", null, null)).isEqualTo(401);
    }

    @Test
    void aTokenSignedWithTheWrongSecretIsRejected() throws Exception {
        String forged = token("another-secret-another-secret-another-secret-1", "u1");
        assertThat(status("GET", "/api/v1/train/bookings", forged, null)).isEqualTo(401);
        assertThat(status("GET", "/api/v1/train/admin/bookings", forged, null)).isEqualTo(401);
    }

    @Test
    void aValidTokenReachesTheControllersAndRoleIsLeftToTheGateway() throws Exception {
        String valid = token(SECRET, "u1");
        assertThat(status("GET", "/api/v1/train/bookings", valid, null)).isEqualTo(200);
        assertThat(status("GET", "/api/v1/train/admin/bookings", valid, null)).isNotIn(401, 403, 500);
    }

    @Test
    void theSignedIrctcEndpointsRefuseUnsignedCalls() throws Exception {
        int webview = status("GET", "/api/v1/train/public/bookings/TXN1234567/webview", null, null);
        int callback = status("POST", "/api/v1/train/public/bookings/TXN1234567/return", null, "");
        assertThat(webview).isBetween(400, 499);
        assertThat(callback).isBetween(400, 499);
    }
}
