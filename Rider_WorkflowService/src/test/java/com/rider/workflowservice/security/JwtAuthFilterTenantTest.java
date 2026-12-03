package com.rider.workflowservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import javax.crypto.SecretKey;
import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

/** The organization of a request: the token's claim, or {@code X-Tenant-Id} but only on a verified service token. */
class JwtAuthFilterTenantTest {

    private static final String SECRET = "a-test-secret-that-is-long-enough-for-hs256-signing-keys-1234567890";
    private final SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    private final JwtAuthFilter filter = new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 1)), new ObjectMapper(),
            new GatewayElevation("forward-key"));

    private AuthPrincipal call(String role, String tenantClaim, String header, boolean validToken) throws Exception {
        var builder = Jwts.builder().subject("u-1").claim("role", role).claim("roles", List.of(role))
                .expiration(new Date(System.currentTimeMillis() + 60_000));
        if (tenantClaim != null) {
            builder.claim("tenantId", tenantClaim);
        }
        String token = validToken ? builder.signWith(key).compact()
                : builder.signWith(Keys.hmacShaKeyFor("another-secret-another-secret-another-secret-12345678".getBytes(StandardCharsets.UTF_8))).compact();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/workflow/tasks");
        request.setServletPath("/api/v1/workflow/tasks");
        request.addHeader("Authorization", "Bearer " + token);
        if (header != null) {
            request.addHeader(TenantAccessConstants.TENANT_HEADER, header);
        }
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return (AuthPrincipal) request.getAttribute("authPrincipal");
    }

    @Test
    void theTokenClaimIsTheSessionsOrganization() throws Exception {
        assertEquals("org-a", call("ADMIN", "org-a", null, true).tenantId());
    }

    @Test
    void theHeaderIsIgnoredForAPerson() throws Exception {
        assertNull(call("ADMIN", null, "org-b", true).tenantId());
        assertEquals("org-a", call("ADMIN", "org-a", "org-b", true).tenantId());
    }

    @Test
    void aVerifiedServiceTokenMayActInsideAnOrganization() throws Exception {
        assertEquals("org-b", call("SERVICE", null, "org-b", true).tenantId());
        assertNull(call("SERVICE", null, null, true).tenantId());
    }

    @Test
    void aTokenWithTheWrongSignatureNeverGetsAPrincipal() throws Exception {
        assertNull(call("SERVICE", null, "org-b", false));
    }
}
