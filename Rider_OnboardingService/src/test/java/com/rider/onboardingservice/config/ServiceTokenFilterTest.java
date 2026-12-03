package com.rider.onboardingservice.config;

import com.rider.onboardingservice.security.JwtProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ClientResponse;
import org.springframework.web.reactive.function.client.WebClient;
import reactor.core.publisher.Mono;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

/**
 * The service token must be minted for each call and be short-lived. A token minted once at startup lived for
 * {@code jwt.expiry-days} and stopped working after that, taking every call to Workflow down with 401s until a restart.
 */
class ServiceTokenFilterTest {

    private static final String SECRET = "a-test-secret-of-at-least-32-characters-long";
    private final JwtProperties props = new JwtProperties(SECRET, 30);

    private WebClient client(List<ClientRequest> sent) {
        return WebClient.builder().baseUrl("http://workflow.test")
                .filter(WebClientConfig.serviceTokenFilter(props))
                .exchangeFunction(request -> {
                    sent.add(request);
                    return Mono.just(ClientResponse.create(HttpStatus.OK).build());
                }).build();
    }

    private Claims claimsOf(String authorization) {
        return Jwts.parser().verifyWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).build()
                .parseSignedClaims(authorization.substring("Bearer ".length())).getPayload();
    }

    @Test
    void everyRequestCarriesAFreshTokenThatExpiresInMinutesNotDays() throws Exception {
        List<ClientRequest> sent = new ArrayList<>();
        WebClient web = client(sent);

        web.get().uri("/a").retrieve().toBodilessEntity().block();
        Thread.sleep(1100);
        web.get().uri("/b").retrieve().toBodilessEntity().block();

        Claims first = claimsOf(sent.get(0).headers().getFirst("Authorization"));
        Claims second = claimsOf(sent.get(1).headers().getFirst("Authorization"));
        assertEquals("rider-onboarding-service", first.getSubject());
        assertEquals("SERVICE", first.get("role"));
        assertTrue(second.getIssuedAt().after(first.getIssuedAt()), "a new token was minted for the second call");
        long lifetimeSeconds = (first.getExpiration().getTime() - first.getIssuedAt().getTime()) / 1000;
        assertTrue(lifetimeSeconds <= 600, "short-lived, not the 30 day jwt.expiry-days: " + lifetimeSeconds + "s");
    }

    @Test
    void aRequestThatBringsItsOwnTokenIsLeftAlone() {
        List<ClientRequest> sent = new ArrayList<>();

        client(sent).get().uri("/a").headers(h -> h.setBearerAuth("reviewer-token")).retrieve().toBodilessEntity().block();

        assertEquals("Bearer reviewer-token", sent.get(0).headers().getFirst("Authorization"));
    }
}
