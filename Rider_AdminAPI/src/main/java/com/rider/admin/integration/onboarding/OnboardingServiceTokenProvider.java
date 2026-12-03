package com.rider.admin.integration.onboarding;

import com.rider.admin.integration.IntegrationConstants;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Clock;
import java.time.Instant;
import java.util.Date;

/**
 * Mints a short-lived token for AdminAPI-to-onboarding calls. Rider_OnboardingService's internal API (/api/v1/internal/**)
 * accepts only a JWT signed with the shared platform secret ({@code jwt.secret}) whose {@code role} claim is SERVICE; a fresh
 * token per call keeps a leaked one useless within minutes.
 */
@Component
public class OnboardingServiceTokenProvider {

    private final String jwtSecret;
    private final Clock clock;

    public OnboardingServiceTokenProvider(@Value("${jwt.secret:}") String jwtSecret, Clock clock) {
        this.jwtSecret = jwtSecret;
        this.clock = clock;
    }

    public String mintServiceToken() {
        Key key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        Instant now = clock.instant();
        return Jwts.builder()
                .setSubject(IntegrationConstants.ONBOARDING_SERVICE_SUBJECT)
                .claim(IntegrationConstants.ONBOARDING_ROLE_CLAIM, IntegrationConstants.ONBOARDING_SERVICE_ROLE)
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(IntegrationConstants.ONBOARDING_SERVICE_TOKEN_TTL)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }
}
