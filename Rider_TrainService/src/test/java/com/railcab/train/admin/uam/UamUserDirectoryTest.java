package com.railcab.train.admin.uam;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import com.railcab.train.admin.UserSummary;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.ExchangeFunction;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

class UamUserDirectoryTest {

    private static final String SECRET = "test-secret-test-secret-test-secret-123456";
    private static final String UAM_BODY = "{\"success\":true,\"responseObject\":["
            + "{\"id\":\"u1\",\"userName\":\"asha\",\"displayName\":\"Asha Rao\",\"email\":\"a@x.com\","
            + "\"phoneNumber\":{\"countryCode\":\"+91\",\"number\":\"9876543210\"}},"
            + "{\"id\":\"u2\",\"userName\":\"ravi\",\"displayName\":null,\"email\":null,\"phoneNumber\":null}]}";

    /** A mutable clock for cache expiry tests. */
    private static final class TestClock extends Clock {
        private Instant now = Instant.parse("2026-10-06T10:00:00Z");

        @Override
        public java.time.ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(java.time.ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return now;
        }

        void advance(Duration d) {
            now = now.plus(d);
        }
    }

    private final List<ClientRequest> requests = new ArrayList<>();
    private final AtomicInteger calls = new AtomicInteger();
    private final TestClock clock = new TestClock();

    private static ResilientCaller caller() {
        return new ResilientCaller("uam-test", ResilienceProfile.defaults().withCallTimeout(Duration.ofSeconds(2))
                .withMaxAttempts(1).withBreaker(10, 4, 50f, Duration.ofSeconds(30)));
    }

    private UamUserDirectory directory(ExchangeFunction ex, UamDirectoryProperties props) {
        WebClient client = WebClient.builder().baseUrl("http://uam.invalid").exchangeFunction(req -> {
            requests.add(req);
            calls.incrementAndGet();
            return ex.exchange(req);
        }).build();
        return new UamUserDirectory(client, caller(), SECRET, props, clock);
    }

    private static UamDirectoryProperties props() {
        return new UamDirectoryProperties(true, "http://uam.invalid", null, null, null, null, null, null);
    }

    private static Mono<ClientResponse> json(HttpStatus status, String body) {
        return Mono.just(ClientResponse.create(status).header("Content-Type", "application/json").body(body).build());
    }

    @Test
    void resolvesNamesAndPhonesInOneBatchedCall() {
        UamUserDirectory dir = directory(req -> json(HttpStatus.OK, UAM_BODY), props());

        Map<String, UserSummary> out = dir.findAll(List.of("u1", "u2", "u1", "  ", "u3"));

        assertThat(calls.get()).isEqualTo(1);
        assertThat(requests.get(0).url().getRawQuery()).isEqualTo("ids=u1,u2,u3");
        assertThat(out).containsOnlyKeys("u1", "u2");
        assertThat(out.get("u1")).isEqualTo(new UserSummary("u1", "Asha Rao", "9876543210", "a@x.com"));
        assertThat(out.get("u2").name()).isEqualTo("ravi");
        assertThat(out.get("u2").phone()).isNull();
    }

    @Test
    void sendsAShortLivedRolelessServiceTokenSignedWithTheSharedSecret() {
        UamUserDirectory dir = directory(req -> json(HttpStatus.OK, UAM_BODY), props());
        dir.find("u1");

        String header = requests.get(0).headers().getFirst("Authorization");
        assertThat(header).startsWith("Bearer ");
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        // The fixed test clock is in the past relative to real time, so verify the signature with a clock far in the past.
        Claims claims = Jwts.parser().verifyWith(key).clock(() -> java.util.Date.from(clock.instant())).build()
                .parseSignedClaims(header.substring(7)).getPayload();
        assertThat(claims.getSubject()).isEqualTo("train-service");
        assertThat(claims.get("roles")).isNull();
        assertThat(claims.get("role")).isNull();
        assertThat(claims.get("tenantId")).isNull();
        assertThat(claims.getExpiration().toInstant()).isEqualTo(clock.instant().plus(Duration.ofMinutes(2)));
    }

    @Test
    void remembersUsersAndConfirmedMissesUntilTheTtlPasses() {
        UamUserDirectory dir = directory(req -> json(HttpStatus.OK, UAM_BODY), props());

        dir.findAll(List.of("u1", "u3"));
        dir.findAll(List.of("u1", "u3"));
        assertThat(calls.get()).isEqualTo(1);

        clock.advance(Duration.ofSeconds(61));
        dir.findAll(List.of("u1", "u3"));
        assertThat(calls.get()).isEqualTo(2);
    }

    @Test
    void anOutageDegradesToEmptyAndIsNotCached() {
        AtomicInteger n = new AtomicInteger();
        UamUserDirectory dir = directory(req -> n.getAndIncrement() == 0
                ? json(HttpStatus.SERVICE_UNAVAILABLE, "{}") : json(HttpStatus.OK, UAM_BODY), props());

        assertThat(dir.findAll(List.of("u1"))).isEmpty();
        assertThat(dir.find("u1")).isPresent();
    }

    @Test
    void anUnreadableAnswerNeverThrows() {
        UamUserDirectory dir = directory(req -> json(HttpStatus.OK, "<html>oops"), props());
        assertThat(dir.findAll(List.of("u1"))).isEmpty();
        assertThat(dir.find("u1")).isEmpty();
    }

    @Test
    void largeListsAreSplitIntoBatchesAndCappedPerCall() {
        UamDirectoryProperties p = new UamDirectoryProperties(true, "http://uam.invalid", null, null, null, null, 2, 5);
        UamUserDirectory dir = directory(req -> json(HttpStatus.OK, "{\"responseObject\":[]}"), p);

        List<String> ids = IntStream.range(0, 9).mapToObj(i -> "x" + i).collect(Collectors.toList());
        dir.findAll(ids);

        // 9 ids, capped to 5 uncached lookups, 2 per request: 3 requests.
        assertThat(calls.get()).isEqualTo(3);
        String all = requests.stream().map(r -> r.url().getRawQuery()).collect(Collectors.joining("|"));
        assertThat(all).isEqualTo("ids=x0,x1|ids=x2,x3|ids=x4");
    }

    @Test
    void withoutAUamClientNothingIsCalledAndNobodyIsKnown() {
        UamUserDirectory dir = new UamUserDirectory(null, caller(), SECRET, props(), clock);
        assertThat(dir.findAll(List.of("u1"))).isEmpty();
        assertThat(dir.find(null)).isEmpty();
        assertThat(Arrays.asList(calls.get())).containsExactly(0);
    }
}
