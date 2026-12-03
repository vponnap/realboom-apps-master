package com.rider.locationservice.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * This service only ever validates tokens minted by the auth/booking service — it never issues
 * its own. Ports the same HS256 validation logic (and jwt.secret property) as the monolith so a
 * single token works across both.
 */
@Service
public class JwtService {

    private final SecretKey key;

    public JwtService(JwtProperties props) {
        this.key = Keys.hmacShaKeyFor(props.secret().getBytes(StandardCharsets.UTF_8));
    }

    public Claims validateAndExtract(String token) {
        return Jwts.parser()
                .verifyWith(key)
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractUserId(String token) {
        return validateAndExtract(token).getSubject();
    }

    public String extractRole(String token) {
        return validateAndExtract(token).get(SecurityConstants.ROLE_CLAIM, String.class);
    }

    /** The organization of the session (the {@code tenantId} claim), or null when the token carries none. */
    public String extractTenantId(String token) {
        return validateAndExtract(token).get(TenantConstants.TENANT_CLAIM, String.class);
    }

    public boolean isValid(String token) {
        try {
            validateAndExtract(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
