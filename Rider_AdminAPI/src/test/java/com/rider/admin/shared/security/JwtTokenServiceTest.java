package com.rider.admin.shared.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.rider.admin.shared.config.JwtProperties;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.SignatureAlgorithm;
import io.jsonwebtoken.security.Keys;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

/** Verifying the user tokens UAM issues: which secret is used, claim reading, role normalisation and expiry. */
class JwtTokenServiceTest {

    private static final String PLATFORM_SECRET = "platform-secret-platform-secret-platform-secret";
    private static final String FALLBACK_SECRET = "fallback-secret-fallback-secret-fallback-secret";

    private static JwtTokenService service(String platformSecret) {
        JwtProperties properties = new JwtProperties();
        properties.setJwtSecret(FALLBACK_SECRET);
        return new JwtTokenService(properties, platformSecret);
    }

    private static String token(String secret, String subject, Map<String, Object> claims, Date expiry) {
        var builder = Jwts.builder().setSubject(subject).addClaims(claims)
                .signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8)), SignatureAlgorithm.HS256);
        if (expiry != null) {
            builder.setExpiration(expiry);
        }
        return builder.compact();
    }

    private static Date inOneHour() {
        return new Date(System.currentTimeMillis() + 3_600_000);
    }

    @Test
    void readsTheUserIdAndTenantFromAValidToken() {
        JwtTokenService jwt = service(PLATFORM_SECRET);
        String token = token(PLATFORM_SECRET, "u1", Map.of("tenantId", "org-7"), inOneHour());

        assertThat(jwt.extractUserId(token)).isEqualTo("u1");
        assertThat(jwt.extractTenantId(token)).isEqualTo("org-7");
        assertThat(jwt.extractAllClaims(token).getSubject()).isEqualTo("u1");
    }

    @Test
    void aMissingOrBlankTenantClaimIsNull() {
        JwtTokenService jwt = service(PLATFORM_SECRET);

        assertThat(jwt.extractTenantId(token(PLATFORM_SECRET, "u1", Map.of(), inOneHour()))).isNull();
        assertThat(jwt.extractTenantId(token(PLATFORM_SECRET, "u1", Map.of("tenantId", "  "), inOneHour()))).isNull();
    }

    @Test
    void thePlatformSecretWinsAndTheConfiguredOneIsOnlyAFallback() {
        String signedWithFallback = token(FALLBACK_SECRET, "u1", Map.of(), inOneHour());

        assertThat(service(PLATFORM_SECRET).isTokenValid(signedWithFallback)).isFalse();
        assertThat(service("").isTokenValid(signedWithFallback)).isTrue();
        assertThat(service(null).isTokenValid(signedWithFallback)).isTrue();
    }

    @Test
    void theSingleRoleClaimIsTrimmedUpperCasedAndLosesItsRolePrefix() {
        JwtTokenService jwt = service(PLATFORM_SECRET);

        assertThat(jwt.extractRole(token(PLATFORM_SECRET, "u", Map.of("role", " role_admin "), inOneHour())))
                .isEqualTo("ADMIN");
        assertThat(jwt.extractRole(token(PLATFORM_SECRET, "u", Map.of("role", "support"), inOneHour())))
                .isEqualTo("SUPPORT");
    }

    @Test
    void withoutARoleClaimTheFirstOfTheRolesListIsUsed() {
        JwtTokenService jwt = service(PLATFORM_SECRET);
        String token = token(PLATFORM_SECRET, "u", Map.of("roles", List.of("ROLE_OPS", "finance")), inOneHour());

        assertThat(jwt.extractRole(token)).isEqualTo("OPS");
        assertThat(jwt.extractRoles(token)).containsExactly("OPS", "FINANCE");
    }

    @Test
    void aBlankRoleClaimFallsBackToTheRolesList() {
        JwtTokenService jwt = service(PLATFORM_SECRET);
        String token = token(PLATFORM_SECRET, "u", Map.of("role", " ", "roles", List.of("viewer")), inOneHour());

        assertThat(jwt.extractRole(token)).isEqualTo("VIEWER");
    }

    @Test
    void noRolesAtAllGivesNullAndAnEmptyList() {
        JwtTokenService jwt = service(PLATFORM_SECRET);
        String token = token(PLATFORM_SECRET, "u", Map.of(), inOneHour());

        assertThat(jwt.extractRole(token)).isNull();
        assertThat(jwt.extractRoles(token)).isEmpty();
    }

    @Test
    void everyRoleIsListedOnceWhenTheRoleAndRolesClaimsOverlap() {
        JwtTokenService jwt = service(PLATFORM_SECRET);
        String token = token(PLATFORM_SECRET, "u",
                Map.of("roles", List.of("ROLE_ADMIN", " ", "ops"), "role", "admin"), inOneHour());

        assertThat(jwt.extractRoles(token)).containsExactly("ADMIN", "OPS");
    }

    @Test
    void anExpiredTokenIsInvalidAndCannotBeParsed() {
        JwtTokenService jwt = service(PLATFORM_SECRET);
        String expired = token(PLATFORM_SECRET, "u", Map.of(), new Date(System.currentTimeMillis() - 60_000));

        assertThat(jwt.isTokenValid(expired)).isFalse();
        assertThatThrownBy(() -> jwt.extractUserId(expired)).isInstanceOf(JwtException.class);
    }

    @Test
    void aTokenWithoutExpiryIsValidWhileTamperedAndBlankTokensAreNot() {
        JwtTokenService jwt = service(PLATFORM_SECRET);

        assertThat(jwt.isTokenValid(token(PLATFORM_SECRET, "u", Map.of(), null))).isTrue();
        assertThat(jwt.isTokenValid(token("another-secret-another-secret-another-secret", "u", Map.of(), inOneHour())))
                .isFalse();
        assertThat(jwt.isTokenValid("not-a-jwt")).isFalse();
        assertThat(jwt.isTokenValid("")).isFalse();
    }

    @Test
    void theBearerTokenIsTakenFromTheAuthorizationHeader() {
        JwtTokenService jwt = service(PLATFORM_SECRET);

        assertThat(jwt.extractTokenFromHeader("Bearer abc.def")).isEqualTo("abc.def");
        assertThat(jwt.extractTokenFromHeader("Basic abc")).isNull();
        assertThat(jwt.extractTokenFromHeader(null)).isNull();
    }
}
