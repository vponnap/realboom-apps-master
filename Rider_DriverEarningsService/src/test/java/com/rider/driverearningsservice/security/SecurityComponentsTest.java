package com.rider.driverearningsservice.security;

import com.railcab.resilient.TenantIdPropagation;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class SecurityComponentsTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef0123";
    private final JwtService jwtService = new JwtService(new JwtProperties(SECRET, 5));

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private String token(String secret, String subject, String role, String tenant, long expiresInMs) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        var b = Jwts.builder().subject(subject).expiration(new Date(System.currentTimeMillis() + expiresInMs));
        if (role != null) b.claim("role", role);
        if (tenant != null) b.claim("tenantId", tenant);
        return b.signWith(key).compact();
    }

    private void authenticate(AuthPrincipal p) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of()));
    }

    @Test
    void jwtPropertiesRejectsMissingOrShortSecret() {
        assertThatThrownBy(() -> new JwtProperties(null, 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties("  ", 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties("short", 1)).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void jwtPropertiesDefaultsNonPositiveExpiry() {
        assertThat(new JwtProperties(SECRET, 0).expiryDays()).isEqualTo(SecurityConstants.DEFAULT_JWT_EXPIRY_DAYS);
        assertThat(new JwtProperties(SECRET, 7).expiryDays()).isEqualTo(7);
    }

    @Test
    void jwtServiceExtractsClaims() {
        String t = token(SECRET, "u1", "DRIVER", "org-a", 60_000);
        assertThat(jwtService.extractUserId(t)).isEqualTo("u1");
        assertThat(jwtService.extractRole(t)).isEqualTo("DRIVER");
        assertThat(jwtService.extractTenantId(t)).isEqualTo("org-a");
        assertThat(jwtService.isValid(t)).isTrue();
    }

    @Test
    void jwtServiceTenantIsNullWhenAbsent() {
        assertThat(jwtService.extractTenantId(token(SECRET, "u1", "DRIVER", null, 60_000))).isNull();
    }

    @Test
    void jwtServiceRejectsForgedExpiredAndGarbageTokens() {
        assertThat(jwtService.isValid(token("ffffffffffffffffffffffffffffffffffff", "u1", "DRIVER", null, 60_000))).isFalse();
        assertThat(jwtService.isValid(token(SECRET, "u1", "DRIVER", null, -60_000))).isFalse();
        assertThat(jwtService.isValid("not-a-jwt")).isFalse();
        assertThat(jwtService.isValid("")).isFalse();
    }

    @Test
    void authPrincipalRoles() {
        assertThat(new AuthPrincipal("u", "DRIVER").isDriver()).isTrue();
        assertThat(new AuthPrincipal("u", "DRIVER").isCustomer()).isFalse();
        assertThat(new AuthPrincipal("u", "CUSTOMER").isCustomer()).isTrue();
        assertThat(new AuthPrincipal("u", "CUSTOMER").tenantId()).isNull();
    }

    @Test
    void ownershipGuardRequiresAuthentication() {
        assertThatThrownBy(OwnershipGuard::currentPrincipal).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> OwnershipGuard.requireSelf("d1")).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void ownershipGuardRejectsNonPrincipalAuthentication() {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("plain", null));
        assertThatThrownBy(OwnershipGuard::currentUserId).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    void ownershipGuardAllowsSelfAndDeniesOthers() {
        authenticate(new AuthPrincipal("d1", "DRIVER", "org-a"));
        assertThat(OwnershipGuard.currentUserId()).isEqualTo("d1");
        OwnershipGuard.requireSelf("d1");
        assertThatThrownBy(() -> OwnershipGuard.requireSelf("d2"))
                .isInstanceOf(AccessDeniedException.class)
                .hasMessageContaining("only access your own");
    }

    @Test
    void filterAuthenticatesValidTokenAndPropagatesTenantOnlyDuringRequest() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        req.addHeader("Authorization", "Bearer " + token(SECRET, "d1", "DRIVER", "org-a", 60_000));
        String[] seenTenant = new String[1];
        FilterChain chain = (rq, rs) -> seenTenant[0] = MDC.get(TenantIdPropagation.MDC_KEY);

        new JwtAuthenticationFilter(jwtService).doFilter(req, new MockHttpServletResponse(), chain);

        assertThat(seenTenant[0]).isEqualTo("org-a");
        assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isNull();
        var principal = (AuthPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(principal.userId()).isEqualTo("d1");
        assertThat(principal.tenantId()).isEqualTo("org-a");
        assertThat(SecurityContextHolder.getContext().getAuthentication().getAuthorities())
                .extracting(Object::toString).containsExactly("ROLE_DRIVER");
    }

    @Test
    void filterWithoutBearerHeaderLeavesRequestAnonymous() throws Exception {
        boolean[] called = {false};
        new JwtAuthenticationFilter(jwtService).doFilter(new MockHttpServletRequest("GET", "/x"),
                new MockHttpServletResponse(), (rq, rs) -> called[0] = true);
        assertThat(called[0]).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        MockHttpServletRequest basic = new MockHttpServletRequest("GET", "/x");
        basic.addHeader("Authorization", "Basic abc");
        new JwtAuthenticationFilter(jwtService).doFilter(basic, new MockHttpServletResponse(), (rq, rs) -> { });
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void filterIgnoresInvalidTokenButStillContinuesChain() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        req.addHeader("Authorization", "Bearer garbage");
        boolean[] called = {false};
        new JwtAuthenticationFilter(jwtService).doFilter(req, new MockHttpServletResponse(), (rq, rs) -> called[0] = true);
        assertThat(called[0]).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isNull();
    }

    @Test
    void filterWithTokenWithoutTenantDoesNotSetTenantMdc() throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        req.addHeader("Authorization", "Bearer " + token(SECRET, "d1", "DRIVER", null, 60_000));
        String[] seen = {"unset"};
        new JwtAuthenticationFilter(jwtService).doFilter(req, new MockHttpServletResponse(),
                (rq, rs) -> seen[0] = MDC.get(TenantIdPropagation.MDC_KEY));
        assertThat(seen[0]).isNull();
    }

    @Test
    void filterKeepsExistingAuthentication() throws Exception {
        authenticate(new AuthPrincipal("existing", "SERVICE"));
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        req.addHeader("Authorization", "Bearer " + token(SECRET, "d1", "DRIVER", "org-a", 60_000));
        new JwtAuthenticationFilter(jwtService).doFilter(req, new MockHttpServletResponse(), (rq, rs) -> { });
        var principal = (AuthPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(principal.userId()).isEqualTo("existing");
    }
}
