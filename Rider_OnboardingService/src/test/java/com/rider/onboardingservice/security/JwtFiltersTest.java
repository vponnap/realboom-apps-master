package com.rider.onboardingservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.nio.charset.StandardCharsets;
import java.util.Date;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Token verification and the two request filters: who may reach /internal and /admin, and what principal they carry. */
class JwtFiltersTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";
    private static final String OTHER = "ffffffffffffffffffffffffffffffff-other-key";
    private final ObjectMapper mapper = new ObjectMapper().findAndRegisterModules();

    private static String token(String secret, String subject, String role, String tenant, long ttlMs) {
        var b = Jwts.builder().subject(subject).claim("role", role)
                .expiration(new Date(System.currentTimeMillis() + ttlMs));
        if (tenant != null) {
            b.claim("tenantId", tenant);
        }
        return b.signWith(Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8))).compact();
    }

    private AdminJwtTokenService adminService() {
        AdminJwtProperties p = new AdminJwtProperties();
        p.setJwtSecret(SECRET);
        return new AdminJwtTokenService(p);
    }

    private static MockHttpServletRequest request(String path, String authorization) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", path);
        r.setServletPath(path);
        if (authorization != null) {
            r.addHeader("Authorization", authorization);
        }
        return r;
    }

    // ---- JwtService / JwtProperties ----

    @Test
    void jwtServiceValidatesSignatureAndExposesSubjectAndRole() {
        JwtService jwt = new JwtService(new JwtProperties(SECRET, 5));
        String good = token(SECRET, "u1", "SERVICE", null, 60_000);

        assertEquals("u1", jwt.extractUserId(good));
        assertEquals("SERVICE", jwt.extractRole(good));
        assertTrue(jwt.isValid(good));
        assertFalse(jwt.isValid(token(OTHER, "u1", "SERVICE", null, 60_000)));
        assertFalse(jwt.isValid(token(SECRET, "u1", "SERVICE", null, -60_000)));
        assertFalse(jwt.isValid("garbage"));
    }

    @Test
    void jwtPropertiesRejectWeakSecretsAndDefaultTheExpiry() {
        assertThrows(IllegalStateException.class, () -> new JwtProperties(null, 1));
        assertThrows(IllegalStateException.class, () -> new JwtProperties(" ", 1));
        assertThrows(IllegalStateException.class, () -> new JwtProperties("short", 1));
        assertEquals(30, new JwtProperties(SECRET, 0).expiryDays());
        assertEquals(7, new JwtProperties(SECRET, 7).expiryDays());
    }

    // ---- AdminJwtTokenService ----

    @Test
    void adminTokenServiceReadsClaimsAndTenant() {
        AdminJwtTokenService svc = adminService();
        String t = token(SECRET, "a1", "ADMIN", " org-1 ", 60_000);

        assertEquals("a1", svc.extractUserId(t));
        assertEquals("ADMIN", svc.extractRole(t));
        assertEquals("org-1", svc.extractTenantId(t));
        assertNull(svc.extractTenantId(token(SECRET, "a1", "ADMIN", null, 60_000)));
        assertNull(svc.extractTenantId(token(SECRET, "a1", "ADMIN", "  ", 60_000)));
        assertTrue(svc.isTokenValid(t));
        assertFalse(svc.isTokenValid(token(OTHER, "a1", "ADMIN", null, 60_000)));
        assertFalse(svc.isTokenValid(""));
        assertEquals("abc", svc.extractTokenFromHeader("Bearer abc"));
        assertNull(svc.extractTokenFromHeader("Basic abc"));
        assertNull(svc.extractTokenFromHeader(null));
    }

    @Test
    void authPrincipalKnowsAdminRoles() {
        assertTrue(new AuthPrincipal("u", "admin").isAdmin());
        assertTrue(new AuthPrincipal("u", "SUPER_ADMIN").isAdmin());
        assertFalse(new AuthPrincipal("u", "CUSTOMER").isAdmin());
        assertFalse(new AuthPrincipal("u", null).isAdmin());
    }

    // ---- AdminJwtAuthFilter ----

    @Test
    void adminFilterOnlyGuardsTheAdminPaths() {
        AdminJwtAuthFilter filter = new AdminJwtAuthFilter(adminService(), mapper);
        assertFalse(filter.shouldNotFilter(request("/api/v1/onboarding/admin", null)));
        assertFalse(filter.shouldNotFilter(request("/api/v1/onboarding/admin/types", null)));
        assertTrue(filter.shouldNotFilter(request("/api/v1/onboarding/driver/submissions", null)));
        assertTrue(filter.shouldNotFilter(request("/api/v1/onboarding/administrators", null)));
    }

    @Test
    void adminFilterRejectsMissingOrBadTokensWith401() throws Exception {
        AdminJwtAuthFilter filter = new AdminJwtAuthFilter(adminService(), mapper);

        MockHttpServletResponse none = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request("/api/v1/onboarding/admin/x", null), none, chain);
        assertEquals(HttpServletResponse.SC_UNAUTHORIZED, none.getStatus());
        assertTrue(none.getContentAsString().contains(SecurityConstants.MSG_ADMIN_AUTHENTICATION_REQUIRED));
        assertNull(chain.getRequest());

        MockHttpServletResponse forged = new MockHttpServletResponse();
        filter.doFilter(request("/api/v1/onboarding/admin/x", "Bearer " + token(OTHER, "a", "ADMIN", null, 60_000)), forged, new MockFilterChain());
        assertEquals(401, forged.getStatus());
        assertTrue(forged.getContentAsString().contains(SecurityConstants.MSG_INVALID_ADMIN_TOKEN));
    }

    @Test
    void adminFilterAttachesThePrincipalWithItsOrganization() throws Exception {
        AdminJwtAuthFilter filter = new AdminJwtAuthFilter(adminService(), mapper);
        MockHttpServletRequest req = request("/api/v1/onboarding/admin/x", "Bearer " + token(SECRET, "a1", "ADMIN", "org-7", 60_000));
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertEquals(new AuthPrincipal("a1", "ADMIN", "org-7"), req.getAttribute(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE));
        assertEquals(req, chain.getRequest());
    }

    // ---- JwtAuthFilter (internal, SERVICE only) ----

    @Test
    void internalFilterOnlyGuardsInternalPaths() {
        JwtAuthFilter filter = new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 1)), mapper);
        assertFalse(filter.shouldNotFilter(request("/api/v1/internal", null)));
        assertFalse(filter.shouldNotFilter(request("/api/v1/internal/workflow-callback", null)));
        assertTrue(filter.shouldNotFilter(request("/api/v1/onboarding/driver", null)));
    }

    @Test
    void internalFilterRejectsMissingInvalidAndNonServiceCallers() throws Exception {
        JwtAuthFilter filter = new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 1)), mapper);

        MockHttpServletResponse none = new MockHttpServletResponse();
        filter.doFilter(request("/api/v1/internal/x", null), none, new MockFilterChain());
        assertEquals(401, none.getStatus());
        assertTrue(none.getContentAsString().contains(SecurityConstants.MSG_AUTHENTICATION_REQUIRED));

        MockHttpServletResponse bad = new MockHttpServletResponse();
        filter.doFilter(request("/api/v1/internal/x", "Bearer nonsense"), bad, new MockFilterChain());
        assertEquals(401, bad.getStatus());
        assertTrue(bad.getContentAsString().contains(SecurityConstants.MSG_INVALID_TOKEN));

        MockHttpServletResponse customer = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request("/api/v1/internal/x", "Bearer " + token(SECRET, "c1", "CUSTOMER", null, 60_000)), customer, chain);
        assertEquals(401, customer.getStatus());
        assertTrue(customer.getContentAsString().contains(SecurityConstants.MSG_ACCESS_DENIED));
        assertNull(chain.getRequest());
    }

    @Test
    void internalFilterLetsAServiceThroughAndForwardsItsOrganizationHeader() throws Exception {
        JwtAuthFilter filter = new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 1)), mapper);
        String bearer = "Bearer " + token(SECRET, "svc", "SERVICE", null, 60_000);

        MockHttpServletRequest withTenant = request("/api/v1/internal/x", bearer);
        withTenant.addHeader("X-Tenant-Id", " org-3 ");
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(withTenant, new MockHttpServletResponse(), chain);
        assertEquals(new AuthPrincipal("svc", "SERVICE", "org-3"), withTenant.getAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE));
        assertEquals(withTenant, chain.getRequest());

        MockHttpServletRequest blank = request("/api/v1/internal/x", bearer);
        blank.addHeader("X-Tenant-Id", "  ");
        filter.doFilter(blank, new MockHttpServletResponse(), new MockFilterChain());
        assertEquals(new AuthPrincipal("svc", "SERVICE", null), blank.getAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE));

        MockHttpServletRequest absent = request("/api/v1/internal/x", bearer);
        filter.doFilter(absent, new MockHttpServletResponse(), new MockFilterChain());
        assertNull(((AuthPrincipal) absent.getAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE)).tenantId());
    }
}
