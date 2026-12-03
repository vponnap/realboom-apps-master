package com.railcab.config.security;

import com.railcab.config.config.ConfigSecurityProperties;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;

/** Validates (never issues) bearer tokens minted by Rider_UAM. */
@Service
public class JwtService {
    private final SecretKey key;

    public JwtService(ConfigSecurityProperties properties) {
        String secret = properties.jwtSecret();
        if (secret == null || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalStateException("railcab.config.auth.jwt-secret must be set and at least 32 bytes long");
        }
        this.key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    /** @throws io.jsonwebtoken.JwtException if the token is expired, malformed or badly signed */
    /** The organization of the session (the {@code tenantId} claim), or null when the token carries none. */
    public String extractTenantId(Claims claims) {
        return claims.get(TenantConstants.TENANT_CLAIM, String.class);
    }

    public Claims parse(String token) {
        return Jwts.parser().verifyWith(key).build().parseSignedClaims(token).getPayload();
    }
}
