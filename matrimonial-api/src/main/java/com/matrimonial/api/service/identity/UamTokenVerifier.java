package com.matrimonial.api.service.identity;

import com.matrimonial.api.config.UamAuthProperties;
import com.matrimonial.api.domain.DomainEnums;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Checks an access token issued by Rider_UAM (its secret and issuer) and that it lists this application in its
 * {@code apps} claim, so an account without access here is refused even with a valid token. UAM roles are mapped to this
 * API's roles and the local user record is created on first sight ({@link UamUserMirror}). This API issues no tokens of
 * its own: sign-in, sessions and password handling belong to UAM.
 */
@Service
public class UamTokenVerifier {

    private static final Logger log = LoggerFactory.getLogger(UamTokenVerifier.class);

    private final UamAuthProperties properties;
    private final UamUserMirror mirror;
    private final SecretKey key;

    public UamTokenVerifier(UamAuthProperties properties, UamUserMirror mirror) {
        this.properties = properties;
        this.mirror = mirror;
        if (!StringUtils.hasText(properties.getJwtSecret())) {
            throw new IllegalStateException("app.security.uam.jwt-secret (UAM's JWT_SECRET) is not set");
        }
        this.key = Keys.hmacShaKeyFor(properties.getJwtSecret().getBytes(StandardCharsets.UTF_8));
    }

    /** The caller behind a valid token, or empty when the token is invalid, expired, for another application, or unusable. */
    public Optional<UamPrincipal> verify(String token) {
        try {
            Claims claims = Jwts.parser().verifyWith(key).requireIssuer(properties.getIssuer()).build()
                    .parseSignedClaims(token).getPayload();
            if (!StringUtils.hasText(claims.getSubject())) {
                log.warn("Rejected a UAM token: it has no subject");
                return Optional.empty();
            }
            if (!hasApplicationAccess(claims)) {
                log.warn("Rejected the UAM token of user {}: its apps claim {} does not include {}; grant the user access to that application in UAM",
                        claims.getSubject(), claims.get(UamIdentityConstants.CLAIM_APPLICATIONS), String.join(",", properties.applicationCodes()));
                return Optional.empty();
            }
            Optional<List<String>> franchiseIds = franchiseIds(claims);
            if (franchiseIds.isEmpty()) {
                // Fails closed: a token whose franchise limit cannot be read must not be treated as "no limit".
                log.warn("Rejected the UAM token of user {}: its {} claim is malformed", claims.getSubject(), UamIdentityConstants.CLAIM_FRANCHISE_IDS);
                return Optional.empty();
            }
            Instant issuedAt = claims.getIssuedAt() != null ? claims.getIssuedAt().toInstant() : Instant.EPOCH;
            UamPrincipal principal = new UamPrincipal(claims.getSubject(), mapRoles(claims.get(UamIdentityConstants.CLAIM_ROLES, List.class)),
                    issuedAt, claims.get(UamIdentityConstants.CLAIM_EMAIL, String.class),
                    claims.get(UamIdentityConstants.CLAIM_TENANT_ID, String.class), franchiseIds.get(),
                    claimIds(claims, UamIdentityConstants.CLAIM_OWNED_FRANCHISE_IDS).orElse(null),
                    claimIds(claims, UamIdentityConstants.CLAIM_AGENT_FRANCHISE_IDS).orElse(null));
            return mirror.ensureUser(principal) ? Optional.of(principal) : Optional.empty();
        } catch (JwtException e) {
            // Names the reason (bad signature, wrong issuer, expired) without logging the token itself.
            log.warn("Rejected a UAM token: {}", e.getMessage());
            return Optional.empty();
        } catch (RuntimeException e) {
            log.warn("Rejected a UAM token: {}", e.getClass().getSimpleName());
            return Optional.empty();
        }
    }

    public Optional<String> verifyAndGetUserId(String token) {
        return verify(token).map(UamPrincipal::userId);
    }

    /**
     * The franchise ids in the token: an empty list when the claim is absent or empty (a person in no franchise); an empty
     * Optional when it is present but is not a list of non-blank strings.
     */
    /** The ids in a list claim: empty list when the claim is absent, empty Optional when it is malformed. */
    static Optional<List<String>> claimIds(Claims claims, String name) {
        Object claim = claims.get(name);
        if (claim == null) {
            return Optional.of(List.of());
        }
        if (!(claim instanceof List<?> values)) {
            return Optional.empty();
        }
        List<String> ids = new ArrayList<>();
        for (Object value : values) {
            if (value instanceof String id && !id.isBlank()) {
                ids.add(id.trim());
            }
        }
        return Optional.of(ids);
    }

    static Optional<List<String>> franchiseIds(Claims claims) {
        Object claim = claims.get(UamIdentityConstants.CLAIM_FRANCHISE_IDS);
        if (claim == null) {
            return Optional.of(List.of());
        }
        if (!(claim instanceof List<?> values)) {
            return Optional.empty();
        }
        List<String> ids = new ArrayList<>();
        for (Object value : values) {
            if (!(value instanceof String id) || id.isBlank()) {
                return Optional.empty();
            }
            ids.add(id.trim());
        }
        return Optional.of(List.copyOf(ids));
    }

    private boolean hasApplicationAccess(Claims claims) {
        // The platform super admin administers every application; the gateway still checks each call against its privileges.
        List<?> roles = claims.get(UamIdentityConstants.CLAIM_ROLES, List.class);
        if (roles != null && roles.stream().anyMatch(role -> UamIdentityConstants.UAM_SUPER_ADMIN_ROLE.equalsIgnoreCase(String.valueOf(role)))) {
            return true;
        }
        List<?> applications = claims.get(UamIdentityConstants.CLAIM_APPLICATIONS, List.class);
        return applications != null && applications.stream()
                .anyMatch(code -> properties.applicationCodes().stream().anyMatch(accepted -> accepted.equalsIgnoreCase(String.valueOf(code))));
    }

    /** Operations staff roles become OPS, AGENT and ASSOCIATE become AGENT, and everyone else with access is a CUSTOMER. */
    private List<String> mapRoles(List<?> uamRoles) {
        List<String> mapped = new ArrayList<>();
        for (Object role : uamRoles == null ? List.of() : uamRoles) {
            String name = String.valueOf(role).toUpperCase(Locale.ROOT);
            String target = properties.isOpsRole(name)
                    ? DomainEnums.Role.OPS.name()
                    : UamIdentityConstants.UAM_AGENT_ROLE.equals(name) || UamIdentityConstants.UAM_ASSOCIATE_ROLE.equals(name)
                            ? DomainEnums.Role.AGENT.name() : null;
            if (target != null && !mapped.contains(target)) {
                mapped.add(target);
            }
        }
        if (mapped.isEmpty()) {
            mapped.add(DomainEnums.Role.CUSTOMER.name());
        }
        return mapped;
    }
}
