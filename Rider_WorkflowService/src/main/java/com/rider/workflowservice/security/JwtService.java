package com.rider.workflowservice.security;

import com.rider.workflowservice.common.CommonConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.springframework.stereotype.Service;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Collection;
import java.util.List;

/**
 * Ported verbatim from Rider_PricingService's security.JwtService, trimmed to verification
 * only — this service never issues login tokens, it only validates bearer tokens issued by the
 * shared auth mechanism. Same signing secret (jwt.secret) so signatures match.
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
        return validateAndExtract(token).get(CommonConstants.ROLE_CLAIM, String.class);
    }

    public String extractUsername(String token) {
        return validateAndExtract(token).get("username", String.class);
    }

    /** The organization the session works in (the {@code tenantId} claim); null on service tokens. */
    public String extractTenantId(String token) {
        return validateAndExtract(token).get(CommonConstants.TENANT_CLAIM, String.class);
    }

    /** The full "roles" claim (UAM tokens carry it); empty when absent, e.g. on service tokens. */
    public List<String> extractRoles(String token) {
        Object roles = validateAndExtract(token).get(CommonConstants.ROLES_CLAIM);
        if (!(roles instanceof Collection<?> values)) {
            return List.of();
        }
        return values.stream().filter(String.class::isInstance).map(String.class::cast).toList();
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
