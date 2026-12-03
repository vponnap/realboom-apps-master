package com.rider.admin.integration.uam;

import com.rider.admin.shared.security.SecurityConstants;
import com.rider.admin.integration.IntegrationConstants;
import java.nio.charset.StandardCharsets;
import java.security.Key;
import java.time.Duration;
import java.time.Instant;
import java.util.Date;
import java.util.List;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;

/**
 * Mints a short-lived internal JWT for AdminAPI-to-UAM calls (identity/permission lookups —
 * see {@link UamClient}). UAM has no internal-API-key trust mechanism -- it only accepts real
 * JWTs -- so this signs a synthetic service-account token with the same shared HMAC secret
 * ({@code jwt.secret}, which must match UAM's own jwt-secret) that UAM's own
 * JwtAuthenticationFilter already verifies signature-only, without a DB-backed user lookup,
 * for any caller.
 *
 * <p>Adapted near-verbatim from Rider_NMS's
 * {@code com.railcab.nms.adapters.out.integration.uam.UamServiceTokenProvider}.
 */
@Component
public class UamServiceTokenProvider {


    @Value("${jwt.secret:}")
    private String jwtSecret;

    public String mintServiceToken() {
        Key key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        Instant now = Instant.now();
        return Jwts.builder()
                .setSubject(IntegrationConstants.UAM_SERVICE_SUBJECT)
                .claim(SecurityConstants.ROLES_CLAIM, List.of(IntegrationConstants.UAM_SERVICE_ROLE))
                .setIssuedAt(Date.from(now))
                .setExpiration(Date.from(now.plus(IntegrationConstants.UAM_SERVICE_TOKEN_TTL)))
                .signWith(key, SignatureAlgorithm.HS256)
                .compact();
    }
}
