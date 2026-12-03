package com.rider.locationservice.security;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** JWT validation, the bearer filter, the principal record and the organization scope rules. */
class JwtSecurityTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";

    private final JwtService jwt = new JwtService(new JwtProperties(SECRET, 0));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private String token(String subject, String role, String tenant, long ttlMs) {
        var b = Jwts.builder().subject(subject).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + ttlMs));
        if (tenant != null) {
            b.claim("tenantId", tenant);
        }
        return b.signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    // ── properties ───────────────────────────────────────────────────────

    @Test
    void propertiesRejectMissingOrShortSecretAndDefaultExpiry() {
        assertThatThrownBy(() -> new JwtProperties(null, 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties(" ", 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties("short", 1)).hasMessageContaining("32");
        assertThat(new JwtProperties(SECRET, 0).expiryDays()).isEqualTo(30);
        assertThat(new JwtProperties(SECRET, 5).expiryDays()).isEqualTo(5);
    }

    // ── service ──────────────────────────────────────────────────────────

    @Test
    void serviceExtractsClaims() {
        String t = token("u1", "DRIVER", "org-a", 60_000);

        assertThat(jwt.extractUserId(t)).isEqualTo("u1");
        assertThat(jwt.extractRole(t)).isEqualTo("DRIVER");
        assertThat(jwt.extractTenantId(t)).isEqualTo("org-a");
        assertThat(jwt.isValid(t)).isTrue();
        assertThat(jwt.extractTenantId(token("u1", "DRIVER", null, 60_000))).isNull();
    }

    @Test
    void serviceRejectsExpiredTamperedAndGarbageTokens() {
        assertThat(jwt.isValid(token("u1", "DRIVER", null, -60_000))).isFalse();
        assertThat(jwt.isValid(token("u1", "DRIVER", null, 60_000) + "x")).isFalse();
        assertThat(jwt.isValid("garbage")).isFalse();
        assertThat(jwt.isValid("")).isFalse();
    }

    // ── filter ───────────────────────────────────────────────────────────

    private MockHttpServletResponse run(String authHeader, String[] tenantSeenInChain) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/api/v1/location/x");
        if (authHeader != null) {
            req.addHeader("Authorization", authHeader);
        }
        MockHttpServletResponse res = new MockHttpServletResponse();
        FilterChain chain = (r, s) -> tenantSeenInChain[0] = MDC.get("tenantId");
        new JwtAuthenticationFilter(jwt).doFilter(req, res, chain);
        return res;
    }

    @Test
    void filterAuthenticatesValidBearerAndPropagatesTenantOnlyDuringChain() throws Exception {
        String[] seen = new String[1];

        run("Bearer " + token("u1", "CUSTOMER", "org-a", 60_000), seen);

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth).isNotNull();
        AuthPrincipal p = (AuthPrincipal) auth.getPrincipal();
        assertThat(p.userId()).isEqualTo("u1");
        assertThat(p.tenantId()).isEqualTo("org-a");
        assertThat(p.isCustomer()).isTrue();
        assertThat(p.isDriver()).isFalse();
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_CUSTOMER");
        assertThat(seen[0]).isEqualTo("org-a");
        assertThat(MDC.get("tenantId")).isNull();
    }

    @Test
    void filterIgnoresMissingOrNonBearerHeader() throws Exception {
        run(null, new String[1]);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        run("Basic abc", new String[1]);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void filterLeavesRequestUnauthenticatedOnInvalidToken() throws Exception {
        String[] seen = {"untouched"};

        run("Bearer not-a-jwt", seen);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(seen[0]).isNull();
    }

    @Test
    void filterDoesNotReplaceAnExistingAuthentication() throws Exception {
        var existing = new UsernamePasswordAuthenticationToken("svc", null, java.util.List.of());
        SecurityContextHolder.getContext().setAuthentication(existing);

        run("Bearer " + token("u1", "DRIVER", null, 60_000), new String[1]);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isSameAs(existing);
    }

    // ── principal / tenant access ────────────────────────────────────────

    @Test
    void principalWithoutTenantHasNullTenant() {
        AuthPrincipal p = new AuthPrincipal("u", "DRIVER");
        assertThat(p.tenantId()).isNull();
        assertThat(p.isDriver()).isTrue();
    }

    private void login(AuthPrincipal p) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, java.util.List.of()));
    }

    @Test
    void noCallerIsUnrestricted() {
        assertThat(TenantAccess.scope().unrestricted()).isTrue();
        assertThat(TenantAccess.canSee("org-b")).isTrue();
        assertThat(TenantAccess.stamp()).isNull();
    }

    @Test
    void nonPrincipalAuthenticationIsUnrestricted() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("str", null));
        assertThat(TenantAccess.scope().unrestricted()).isTrue();
    }

    @Test
    void tenantCallerSeesOwnAndUnownedOnly() {
        login(new AuthPrincipal("u", "DRIVER", " org-a "));

        assertThat(TenantAccess.stamp()).isEqualTo("org-a");
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-b")).isFalse();
    }

    @Test
    void userWithoutTenantSeesOnlyUnownedRecords() {
        login(new AuthPrincipal("u", "DRIVER", null));

        assertThat(TenantAccess.stamp()).isNull();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-a")).isFalse();
    }

    @Test
    void serviceCallerWithoutTenantIsUnrestricted() {
        login(new AuthPrincipal("svc", "SERVICE", null));

        assertThat(TenantAccess.canSee("org-a")).isTrue();
    }
}
