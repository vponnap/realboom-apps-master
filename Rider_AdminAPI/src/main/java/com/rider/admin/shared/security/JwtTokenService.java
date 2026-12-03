package com.rider.admin.shared.security;

import com.rider.admin.shared.config.JwtProperties;
import io.jsonwebtoken.*;
import io.jsonwebtoken.security.Keys;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Date;
import java.util.List;
import java.util.Locale;

/**
 * Verifies the user access tokens that reach AdminAPI through the gateway. Those tokens are issued
 * by Rider_UAM (AdminAPI's own admin login is gone), so they are verified with the shared platform
 * secret {@code jwt.secret} -- the same one UAM and the gateway use. {@code app.security.jwt-secret}
 * is only a fallback for environments that have not set JWT_SECRET yet.
 */
@Slf4j
@Service
public class JwtTokenService {

    private final Key signingKey;

    public JwtTokenService(JwtProperties jwtProperties, @Value("${jwt.secret:}") String platformSecret) {
        String secret = StringUtils.hasText(platformSecret) ? platformSecret : jwtProperties.getJwtSecret();
        this.signingKey = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
    }

    public Claims extractAllClaims(String token) {
        return Jwts.parserBuilder()
                .setSigningKey(signingKey)
                .build()
                .parseClaimsJws(token)
                .getBody();
    }

    /** The organization of the session (the {@code tenantId} claim), or null when the token carries none. */
    public String extractTenantId(String token) {
        Object tenant = extractAllClaims(token).get(SecurityConstants.TENANT_CLAIM);
        return tenant == null || String.valueOf(tenant).isBlank() ? null : String.valueOf(tenant);
    }

    /** The user's display name (the {@code fullName} claim), or null when the token carries none. */
    public String extractFullName(String token) {
        Object name = extractAllClaims(token).get(SecurityConstants.FULL_NAME_CLAIM);
        return name == null || String.valueOf(name).isBlank() ? null : String.valueOf(name);
    }

    public String extractUserId(String token) {
        return extractAllClaims(token).getSubject();
    }

    /** UAM's primary role ({@code role} claim), or the first of {@code roles} when absent. */
    public String extractRole(String token) {
        Claims claims = extractAllClaims(token);
        Object role = claims.get(SecurityConstants.ROLE_CLAIM);
        if (role instanceof String value && StringUtils.hasText(value)) {
            return normalizeRole(value);
        }
        List<String> roles = rolesFrom(claims);
        return roles.isEmpty() ? null : roles.get(0);
    }

    /** Every role the user holds: UAM's {@code roles} list plus the single {@code role} claim. */
    public List<String> extractRoles(String token) {
        return rolesFrom(extractAllClaims(token));
    }

    public boolean isTokenValid(String token) {
        try {
            Claims claims = extractAllClaims(token);
            return claims.getExpiration() == null || !claims.getExpiration().before(new Date());
        } catch (JwtException | IllegalArgumentException e) {
            log.debug("Invalid JWT token: {}", e.getMessage());
            return false;
        }
    }

    public String extractTokenFromHeader(String authHeader) {
        if (authHeader != null && authHeader.startsWith(SecurityConstants.BEARER_PREFIX)) {
            return authHeader.substring(SecurityConstants.BEARER_PREFIX.length());
        }
        return null;
    }

    private List<String> rolesFrom(Claims claims) {
        List<String> roles = new ArrayList<>();
        if (claims.get(SecurityConstants.ROLES_CLAIM) instanceof Collection<?> values) {
            values.forEach(value -> addRole(roles, String.valueOf(value)));
        }
        if (claims.get(SecurityConstants.ROLE_CLAIM) instanceof String value) {
            addRole(roles, value);
        }
        return roles;
    }

    private void addRole(List<String> roles, String value) {
        if (!StringUtils.hasText(value)) {
            return;
        }
        String role = normalizeRole(value);
        if (!roles.contains(role)) {
            roles.add(role);
        }
    }

    private String normalizeRole(String value) {
        String role = value.trim().toUpperCase(Locale.ROOT);
        return role.startsWith(SecurityConstants.ROLE_PREFIX) ? role.substring(SecurityConstants.ROLE_PREFIX.length()) : role;
    }
}
