package com.rider.rideservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.core.env.Environment;
import org.springframework.core.env.Profiles;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;

/**
 * HS256 JWT validation (and, for local/test tooling, issuance) — this service does not own
 * login/registration, it only needs to know who is calling. See SecurityConfig javadoc for
 * why tokens are trusted as issued elsewhere in the platform.
 */
@Service
@EnableConfigurationProperties(JwtProperties.class)
public class JwtService {

    private final SecretKey key;
    private final long expiryMs;

    /**
     * The committed fallback in application.properties is only for local runs and tests. Tokens are issued by
     * UAM with the platform-wide {@code JWT_SECRET}, so a deployed instance that never received that variable
     * would validate against a different key and reject every token with a bare 401. Failing at startup makes
     * that misconfiguration obvious.
     */
    public JwtService(JwtProperties props, Environment environment) {
        if (environment.getProperty("JWT_SECRET") == null
                && environment.acceptsProfiles(Profiles.of("dev", "staging", "prod"))) {
            throw new IllegalStateException(
                    "JWT_SECRET is not set: set it to the same value UAM and the gateway use, "
                            + "otherwise every bearer token is rejected with 401");
        }
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
        this.expiryMs = props.expiryDays() * 24L * 60 * 60 * 1000;
    }

    /** Issues a token for local/test tooling — production tokens come from the identity/auth service. */
    public String generateToken(String userId, String role) {
        Date now = new Date();
        return Jwts.builder()
                .subject(userId)
                .claim(SecurityConstants.ROLE_CLAIM, role)
                .issuedAt(now)
                .expiration(new Date(now.getTime() + expiryMs))
                .signWith(key)
                .compact();
    }

    /** @throws JwtException if the token is malformed, expired, or fails signature verification. */
    public Claims validateAndExtract(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    /** @throws JwtException if the token is invalid. */
    public String extractUserId(String token) {
        return validateAndExtract(token).getSubject();
    }

    /** @throws JwtException if the token is invalid. */
    public String extractRole(String token) {
        return validateAndExtract(token).get(SecurityConstants.ROLE_CLAIM, String.class);
    }

    /** The organization of the session (the {@code tenantId} claim), or null when the token carries none. */
    public String extractTenantId(String token) {
        return validateAndExtract(token).get(SecurityConstants.TENANT_CLAIM, String.class);
    }

    /** Non-throwing validity check — swallows JwtException/IllegalArgumentException. */
    public boolean isValid(String token) {
        try {
            validateAndExtract(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
