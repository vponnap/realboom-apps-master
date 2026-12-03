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
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Workflow is a back-office tool: applicant accounts are refused whatever the gateway lets through. */
class JwtAuthFilterTest {

    private static final String SECRET = "a-test-secret-that-is-long-enough-for-hs256-signing-keys-1234567890";
    private final SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
    private final JwtAuthFilter filter = new JwtAuthFilter(new JwtService(new JwtProperties(SECRET, 1)), new ObjectMapper(),
            new GatewayElevation("forward-key"));

    private String token(String subject, String role, List<String> roles) {
        return Jwts.builder().subject(subject).claim("role", role).claim("roles", roles)
                .expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();
    }

    private MockHttpServletResponse call(String bearer, MockHttpServletRequest[] seen) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/workflow/tasks");
        request.setServletPath("/api/v1/workflow/tasks");
        request.addHeader("Authorization", "Bearer " + bearer);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        seen[0] = request;
        return response;
    }

    @Test
    void aStaffAccountIsLetThroughAsThemselves() throws Exception {
        MockHttpServletRequest[] seen = new MockHttpServletRequest[1];
        MockHttpServletResponse response = call(token("staff-1", "ADMIN", List.of("ADMIN", "KYC_REVIEWER")), seen);

        assertEquals(200, response.getStatus());
        AuthPrincipal principal = (AuthPrincipal) seen[0].getAttribute("authPrincipal");
        assertNotNull(principal);
        assertEquals("staff-1", principal.userId());
        assertTrue(principal.allRoles().contains("KYC_REVIEWER"));
    }

    @Test
    void aDriverOrCustomerAccountIsRefused() throws Exception {
        for (String role : new String[]{"DRIVER", "CUSTOMER", "VENDOR"}) {
            MockHttpServletRequest[] seen = new MockHttpServletRequest[1];
            MockHttpServletResponse response = call(token("applicant-1", role, List.of(role)), seen);

            assertEquals(403, response.getStatus(), role);
            assertNull(seen[0].getAttribute("authPrincipal"), role);
        }
    }

    @Test
    void aBackendServiceIsNotTreatedAsAnApplicant() throws Exception {
        MockHttpServletRequest[] seen = new MockHttpServletRequest[1];
        MockHttpServletResponse response = call(token("rider-onboarding-service", "SERVICE", List.of()), seen);

        assertEquals(200, response.getStatus());
        assertFalse(((AuthPrincipal) seen[0].getAttribute("authPrincipal")).isEndUser());
    }
}
