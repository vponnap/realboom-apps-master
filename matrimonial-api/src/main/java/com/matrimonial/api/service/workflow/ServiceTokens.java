package com.matrimonial.api.service.workflow;

import com.matrimonial.api.util.SecurityConstants;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.http.HttpHeaders;
import org.springframework.web.reactive.function.client.ClientRequest;
import org.springframework.web.reactive.function.client.ExchangeFilterFunction;
import reactor.core.publisher.Mono;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.Date;

/** Service-identity JWTs (role SERVICE) for calls to other Rider services, minted per request so they never expire mid-use. */
public final class ServiceTokens {

    /** How long a minted token lives; it only has to outlast one call. */
    public static final Duration TTL = Duration.ofMinutes(5);
    public static final String SERVICE_ROLE = "SERVICE";
    public static final String ROLE_CLAIM = "role";

    private ServiceTokens() {
    }

    /** A freshly signed token for {@code subject}. */
    public static String mint(String secret, String subject) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        Date now = new Date();
        return Jwts.builder().subject(subject).claim(ROLE_CLAIM, SERVICE_ROLE)
                .issuedAt(now).expiration(new Date(now.getTime() + TTL.toMillis())).signWith(key).compact();
    }

    /**
     * Adds a fresh {@code Authorization: Bearer} token to each request. With a blank secret nothing is added, so the call
     * fails at the receiver with 401 rather than the API failing to start.
     */
    public static ExchangeFilterFunction filter(String secret, String subject) {
        return ExchangeFilterFunction.ofRequestProcessor(request -> {
            if (secret == null || secret.isBlank() || request.headers().containsKey(HttpHeaders.AUTHORIZATION)) {
                return Mono.just(request);
            }
            return Mono.just(ClientRequest.from(request)
                    .header(HttpHeaders.AUTHORIZATION, SecurityConstants.BEARER_PREFIX + mint(secret, subject)).build());
        });
    }
}
