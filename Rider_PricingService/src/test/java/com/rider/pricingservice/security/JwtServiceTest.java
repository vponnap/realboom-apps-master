package com.rider.pricingservice.security;

import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class JwtServiceTest {

    static final String SECRET = "unit-test-secret-that-is-at-least-32-chars-long";
    private final JwtService service = new JwtService(new JwtProperties(SECRET, 1));

    static String token(String secret, String tenant, long ttlMs) {
        var builder = Jwts.builder().subject("user-1").claim(TenantConstants.ROLE_CLAIM, "ADMIN")
                .expiration(new Date(System.currentTimeMillis() + ttlMs));
        if (tenant != null) {
            builder.claim(TenantConstants.TENANT_CLAIM, tenant);
        }
        return builder.signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
    }

    @Test
    void extractsSubjectRoleAndTenant() {
        String t = token(SECRET, "org-a", 60_000);

        assertThat(service.extractUserId(t)).isEqualTo("user-1");
        assertThat(service.extractRole(t)).isEqualTo("ADMIN");
        assertThat(service.extractTenantId(t)).isEqualTo("org-a");
        assertThat(service.isValid(t)).isTrue();
    }

    @Test
    void tenantIsNullWhenTheTokenCarriesNone() {
        assertThat(service.extractTenantId(token(SECRET, null, 60_000))).isNull();
    }

    @Test
    void invalidTokensAreRejected() {
        assertThat(service.isValid("garbage")).isFalse();
        assertThat(service.isValid(token(SECRET, null, -60_000))).isFalse();
        assertThat(service.isValid(token("a-different-secret-that-is-also-32-chars-long!", null, 60_000))).isFalse();
        assertThatThrownBy(() -> service.validateAndExtract("garbage")).isInstanceOf(JwtException.class);
    }
}
