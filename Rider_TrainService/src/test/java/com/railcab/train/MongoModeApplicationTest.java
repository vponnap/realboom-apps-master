package com.railcab.train;

import com.railcab.train.booking.repository.TrainBookingRepository;
import com.railcab.train.lock.MongoSchedulerLock;
import com.railcab.train.lock.SchedulerLock;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.ApplicationContext;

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
 * Starts the WHOLE application on MongoDB (embedded server, the default persistence type) and drives it over
 * HTTP: proves the Mongo adapters, the Mongo scheduler lock, the sequence, security and the controllers wire
 * together, and that no PostgreSQL/JPA bean is created in this mode.
 */
@SpringBootTest(classes = TrainServiceApplication.class, webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT,
        properties = {
                "spring.profiles.active=dev,test-mongo",
                "de.flapdoodle.mongodb.embedded.version=7.0.5",
                "railcab.train.auth.jwt-secret=test-secret-test-secret-test-secret-123456",
                "railcab.train.reconciliation.enabled=false",
                "railcab.train.report-jobs.enabled=false"
        })
class MongoModeApplicationTest {
    private static final String SECRET = "test-secret-test-secret-test-secret-123456";

    @LocalServerPort
    private int port;
    @Autowired
    private ApplicationContext context;
    @Autowired
    private TrainBookingRepository bookings;
    @Autowired
    private SchedulerLock lock;

    private final HttpClient http = HttpClient.newHttpClient();

    private HttpResponse<String> call(String method, String path, String bearer, String body) throws Exception {
        HttpRequest.Builder b = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
                .header("Content-Type", "application/json");
        if (bearer != null) {
            b.header("Authorization", "Bearer " + bearer);
        }
        b.method(method, body == null ? HttpRequest.BodyPublishers.noBody() : HttpRequest.BodyPublishers.ofString(body));
        return http.send(b.build(), HttpResponse.BodyHandlers.ofString());
    }

    private static String token(String userId) {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        return Jwts.builder().subject(userId).claim("roles", List.of("ADMIN"))
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    @Test
    void mongoBeansAreActiveAndSqlBeansAreNot() {
        assertThat(lock).isInstanceOf(MongoSchedulerLock.class);
        assertThat(bookings.getClass().getSimpleName()).contains("Mongo");
        assertThat(context.getBeanNamesForType(javax.sql.DataSource.class)).isEmpty();
        // The dashboard rollup is PostgreSQL only: neither its service nor its job exists here (the job once did, without its service).
        assertThat(context.getBeanNamesForType(com.railcab.train.admin.dashboard.rollup.TrainDashboardRollupService.class)).isEmpty();
        assertThat(context.getBeanNamesForType(com.railcab.train.admin.dashboard.rollup.TrainDashboardRollupJob.class)).isEmpty();
    }

    @Test
    void anAdminCanCreateAndListACommissionThroughHttpOnMongo() throws Exception {
        String admin = token("admin-1");
        String create = "{\"requestObject\":{\"class_code\":\"SLX\",\"commission_type\":\"percentage\","
                + "\"commission_value\":5,\"description\":\"mongo smoke\"}}";
        HttpResponse<String> created = call("POST", "/api/v1/train/admin/class-commissions", admin, create);
        assertThat(created.statusCode()).as(created.body()).isBetween(200, 201);

        HttpResponse<String> list = call("GET", "/api/v1/train/admin/class-commissions", admin, null);
        assertThat(list.statusCode()).isEqualTo(200);
        assertThat(list.body()).contains("SLX");

        HttpResponse<String> duplicate = call("POST", "/api/v1/train/admin/class-commissions", admin, create);
        assertThat(duplicate.statusCode()).isEqualTo(409);
    }

    @Test
    void usersGetAnEmptyBookingListAndGuestsAreRefused() throws Exception {
        assertThat(call("GET", "/api/v1/train/bookings", token("u-1"), null).statusCode()).isEqualTo(200);
        assertThat(call("GET", "/api/v1/train/bookings", null, null).statusCode()).isEqualTo(401);
    }

    @Test
    void theSchedulerLockWorksOnMongoThroughTheSpringBean() {
        assertThat(lock.tryAcquire("app-test", 60_000)).isTrue();
        lock.release("app-test");
    }
}
