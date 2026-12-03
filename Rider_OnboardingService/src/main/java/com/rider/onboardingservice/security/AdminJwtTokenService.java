package com.rider.onboardingservice.security;

import com.rider.onboardingservice.common.OnboardingCommonConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/**
 * Copied (verification path only — this service never issues admin tokens) from
 * Rider_AdminAPI's shared.security.JwtTokenService (same fields/method names/logic). One
 * deviation: AdminAPI's original uses jjwt 0.11.x's Jwts.parserBuilder()/parseClaimsJws
 * call style, but this project's jjwt-api version (0.12.6, needed for JwtService's 0.12.x
 * style parser().verifyWith() calls) removed those methods outright rather than merely
 * deprecating them, so the equivalent non-deprecated 0.12.x calls are used here instead —
 * same signing key/algorithm, so tokens issued by AdminAPI's actual JwtTokenService still
 * validate correctly.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class AdminJwtTokenService {

    private final AdminJwtProperties jwtProperties;

    private SecretKey getSigningKey() {
        byte[] keyBytes = jwtProperties.getJwtSecret().getBytes(StandardCharsets.UTF_8);
        return Keys.hmacShaKeyFor(keyBytes);
    }

    public Claims extractAllClaims(String token) {
        return Jwts.parser()
                .verifyWith(getSigningKey())
                .build()
                .parseSignedClaims(token)
                .getPayload();
    }

    public String extractUserId(String token) {
        return extractAllClaims(token).getSubject();
    }

    public String extractRole(String token) {
        return (String) extractAllClaims(token).get(OnboardingCommonConstants.ROLE_CLAIM);
    }

    /** The organization of the session (the {@code tenantId} claim), or null when the token has none. */
    public String extractTenantId(String token) {
        Object claim = extractAllClaims(token).get(TenantAccessConstants.TENANT_CLAIM);
        return claim instanceof String text && !text.isBlank() ? text.trim() : null;
    }

    public boolean isTokenValid(String token) {
        try {
            extractAllClaims(token);
            return true;
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid admin JWT token: {}", e.getMessage());
            return false;
        }
    }

    public String extractTokenFromHeader(String authHeader) {
        if (authHeader != null && authHeader.startsWith(OnboardingCommonConstants.BEARER_PREFIX)) {
            return authHeader.substring(OnboardingCommonConstants.BEARER_PREFIX.length());
        }
        return null;
    }
}
