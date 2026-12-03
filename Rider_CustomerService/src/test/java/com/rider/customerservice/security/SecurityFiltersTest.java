package com.rider.customerservice.security;

import com.rider.customerservice.client.UamServiceClient;
import com.rider.customerservice.config.CorrelationIdFilter;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Authentication filters, JWT parsing, ownership guard and tenant scope. */
class SecurityFiltersTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef0123";
    private final JwtService jwt = new JwtService(new JwtProperties(SECRET, 1));

    @BeforeEach
    @AfterEach
    void reset() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private String token(Map<String, Object> claims, String subject, long ttlMillis) {
        return Jwts.builder().claims(claims).subject(subject)
                .expiration(new Date(System.currentTimeMillis() + ttlMillis))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private void signIn(AuthPrincipal p) {
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(p, null, List.of()));
    }

    // ---- JwtProperties ----

    @Test
    void jwtProperties_validatesSecretAndDefaultsExpiry() {
        assertThrows(IllegalStateException.class, () -> new JwtProperties(null, 1));
        assertThrows(IllegalStateException.class, () -> new JwtProperties(" ", 1));
        assertThrows(IllegalStateException.class, () -> new JwtProperties("short", 1));
        assertTrue(new JwtProperties(SECRET, 0).expiryDays() > 0);
        assertEquals(7, new JwtProperties(SECRET, 7).expiryDays());
    }

    // ---- JwtService ----

    @Test
    void jwtService_extractsClaimsAndValidity() {
        String t = token(Map.of("role", "CUSTOMER", "tenantId", "org-a"), "u1", 60_000);
        assertEquals("u1", jwt.extractUserId(t));
        assertEquals("CUSTOMER", jwt.extractRole(t));
        assertEquals("org-a", jwt.extractTenantId(t));
        assertTrue(jwt.isValid(t));
        assertFalse(jwt.isValid("garbage"));
        assertFalse(jwt.isValid(token(Map.of(), "u1", -60_000)));
    }

    @Test
    void accountFromAuthorization_readsClaimsOrIsEmpty() {
        assertTrue(jwt.accountFromAuthorization(null).isEmpty());
        assertTrue(jwt.accountFromAuthorization("Basic abc").isEmpty());
        assertTrue(jwt.accountFromAuthorization("Bearer not-a-jwt").isEmpty());

        UamServiceClient.UamAccount full = jwt.accountFromAuthorization("bearer "
                + token(Map.of("fullName", " Asha ", "email", "a@x.io", "username", "9876543210"), "u", 60_000)).orElseThrow();
        assertEquals("Asha", full.name());
        assertEquals("a@x.io", full.email());
        assertEquals("+919876543210", full.phoneNumber());

        UamServiceClient.UamAccount byName = jwt.accountFromAuthorization("Bearer "
                + token(Map.of("username", "asha"), "u", 60_000)).orElseThrow();
        assertEquals("asha", byName.name());
        assertNull(byName.phoneNumber());

        UamServiceClient.UamAccount phoneOnly = jwt.accountFromAuthorization("Bearer "
                + token(Map.of("username", "9876543210"), "u", 60_000)).orElseThrow();
        assertNull(phoneOnly.name());
        assertEquals("+919876543210", phoneOnly.phoneNumber());

        assertTrue(jwt.accountFromAuthorization("Bearer " + token(Map.of("fullName", "  "), "u", 60_000)).isEmpty());
    }

    // ---- JwtAuthenticationFilter ----

    private AtomicReference<String> runJwtFilter(String header) throws Exception {
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt);
        MockHttpServletRequest req = new MockHttpServletRequest("GET", "/x");
        if (header != null) {
            req.addHeader("Authorization", header);
        }
        AtomicReference<String> mdcSeen = new AtomicReference<>();
        filter.doFilter(req, new MockHttpServletResponse(), (rq, rs) -> mdcSeen.set(MDC.get("tenantId")));
        return mdcSeen;
    }

    @Test
    void jwtFilter_validTokenAuthenticatesAndPublishesTenant() throws Exception {
        String t = token(Map.of("role", "CUSTOMER", "tenantId", "org-a"), "u1", 60_000);
        AtomicReference<String> seen = new AtomicReference<>();
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + t);
        filter.doFilter(req, new MockHttpServletResponse(), (rq, rs) -> {
            AuthPrincipal p = (AuthPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
            seen.set(p.userId() + "/" + p.tenantId());
        });
        assertEquals("u1/org-a", seen.get());
        assertNull(MDC.get("tenantId"), "MDC must be cleaned after the request");
    }

    @Test
    void jwtFilter_missingOrInvalidTokenLeavesRequestAnonymous() throws Exception {
        runJwtFilter(null);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        runJwtFilter("Bearer broken");
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        runJwtFilter("Token abc");
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    @Test
    void jwtFilter_doesNotOverrideExistingAuthentication() throws Exception {
        signIn(new AuthPrincipal("existing", "SERVICE"));
        runJwtFilter("Bearer " + token(Map.of("role", "CUSTOMER"), "u1", 60_000));
        assertEquals("existing", ((AuthPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).userId());
    }

    // ---- ServiceAuthenticationFilter ----

    private void runServiceFilter(String secret, String suppliedToken, String tenant) throws Exception {
        MockHttpServletRequest req = new MockHttpServletRequest();
        if (suppliedToken != null) {
            req.addHeader(ServiceAuthenticationFilter.HEADER, suppliedToken);
        }
        if (tenant != null) {
            req.addHeader(ServiceAuthenticationFilter.TENANT_HEADER, tenant);
        }
        new ServiceAuthenticationFilter(secret).doFilter(req, new MockHttpServletResponse(), new MockFilterChain());
    }

    @Test
    void serviceFilter_correctTokenGrantsServiceRoleWithOptionalTenant() throws Exception {
        runServiceFilter("s3cret", "s3cret", " org-a ");
        AuthPrincipal p = (AuthPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertEquals(AuthPrincipal.SERVICE_ROLE, p.role());
        assertEquals("org-a", p.tenantId());
        SecurityContextHolder.clearContext();
        runServiceFilter("s3cret", "s3cret", " ");
        assertNull(((AuthPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).tenantId());
    }

    @Test
    void serviceFilter_wrongMissingOrBlankSecretFailsClosed() throws Exception {
        runServiceFilter("s3cret", "wrong", null);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        runServiceFilter("s3cret", null, null);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        runServiceFilter("", "", null);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        runServiceFilter(null, "x", null);
        assertNull(SecurityContextHolder.getContext().getAuthentication());
    }

    // ---- CorrelationIdFilter ----

    @Test
    void correlationFilter_echoesInboundIdOrMintsOne() throws Exception {
        CorrelationIdFilter filter = new CorrelationIdFilter();
        AtomicReference<String> inside = new AtomicReference<>();
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("X-Correlation-ID", "abc-123");
        MockHttpServletResponse res = new MockHttpServletResponse();
        filter.doFilter(req, res, (a, b) -> inside.set(MDC.get("correlationId")));
        assertEquals("abc-123", res.getHeader("X-Correlation-ID"));
        assertEquals("abc-123", inside.get());

        MockHttpServletResponse res2 = new MockHttpServletResponse();
        MockHttpServletRequest blank = new MockHttpServletRequest();
        blank.addHeader("X-Correlation-ID", " ");
        filter.doFilter(blank, res2, new MockFilterChain());
        assertNotNull(res2.getHeader("X-Correlation-ID"));
        assertFalse(res2.getHeader("X-Correlation-ID").isBlank());
        assertNull(MDC.get("correlationId"));
    }

    // ---- OwnershipGuard / TenantAccess ----

    @Test
    void ownershipGuard_requiresAuthenticationAndSelf() {
        assertThrows(AccessDeniedException.class, OwnershipGuard::currentUserId);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken("plain-string", null));
        assertThrows(AccessDeniedException.class, OwnershipGuard::currentPrincipal);
        signIn(new AuthPrincipal("u1", "CUSTOMER"));
        assertEquals("u1", OwnershipGuard.currentUserId());
        OwnershipGuard.requireSelf("u1");
        assertThrows(AccessDeniedException.class, () -> OwnershipGuard.requireSelf("u2"));
    }

    @Test
    void tenantAccess_scopesByPrincipal() {
        assertTrue(TenantAccess.scope().unrestricted(), "no authentication is internal/unrestricted");
        assertNull(TenantAccess.stamp());
        assertEquals("", TenantAccess.jpqlClause("c"));

        signIn(new AuthPrincipal("u", "CUSTOMER", " org-a "));
        assertEquals("org-a", TenantAccess.stamp());
        assertTrue(TenantAccess.canSee("org-a"));
        assertTrue(TenantAccess.canSee(null));
        assertFalse(TenantAccess.canSee("org-b"));
        assertTrue(TenantAccess.jpqlClause("c").contains("c.tenantId = :tenantId"));

        signIn(new AuthPrincipal("u", "CUSTOMER", null));
        assertFalse(TenantAccess.scope().unrestricted());
        assertFalse(TenantAccess.scope().hasTenant());
        assertTrue(TenantAccess.canSee(null));
        assertFalse(TenantAccess.canSee("org-b"));
        assertTrue(TenantAccess.jpqlClause("c").contains("IS NULL"));

        signIn(new AuthPrincipal("svc", AuthPrincipal.SERVICE_ROLE, null));
        assertTrue(TenantAccess.canSee("org-b"));
    }

    @Test
    void authPrincipal_roleHelpers() {
        assertTrue(new AuthPrincipal("u", "CUSTOMER").isCustomer());
        assertTrue(new AuthPrincipal("u", "DRIVER").isDriver());
        assertFalse(new AuthPrincipal("u", "DRIVER").isCustomer());
        assertEquals(Optional.empty(), jwt.accountFromAuthorization(""));
    }
}
