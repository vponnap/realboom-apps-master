package com.railcab.franchise.config.security;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.List;

import javax.crypto.SecretKey;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.franchise.config.CorrelationIdFilter;
import com.railcab.franchise.config.FranchiseSecurityProperties;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Token handling: who is let in, which organization they are in, and that nothing unusable ever gets through. */
class SecurityFiltersTest {
    private static final String SECRET = "test-secret-test-secret-test-secret-123456";
    private final JwtService jwt = new JwtService(new FranchiseSecurityProperties(SECRET));
    private final SimpleMeterRegistry meters = new SimpleMeterRegistry();

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private static String token(String secret, String subject, Object roles, String tenant, long ttlMs) {
        SecretKey key = Keys.hmacShaKeyFor(secret.getBytes(StandardCharsets.UTF_8));
        var builder = Jwts.builder().subject(subject).expiration(new Date(System.currentTimeMillis() + ttlMs)).claim("roles", roles);
        if (tenant != null) {
            builder.claim("tenantId", tenant);
        }
        return builder.signWith(key).compact();
    }

    private MockHttpServletRequest withBearer(String token) {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (token != null) {
            request.addHeader("Authorization", "Bearer " + token);
        }
        return request;
    }

    /** Runs the user filter and reports the tenant seen in MDC while the rest of the chain ran. */
    private String[] runUserFilter(MockHttpServletRequest request) throws Exception {
        String[] seen = new String[1];
        new JwtAuthenticationFilter(jwt, meters).doFilter(request, new MockHttpServletResponse(), (req, res) -> seen[0] = MDC.get("tenantId"));
        return seen;
    }

    @Test
    void aShortOrMissingSecretStopsTheServiceFromStarting() {
        assertThatThrownBy(() -> new JwtService(new FranchiseSecurityProperties("short"))).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtService(new FranchiseSecurityProperties(null))).isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aValidUserTokenAuthenticatesWithItsRolesAndOrganizationAndTheTenantIsInMdcOnlyDuringTheRequest() throws Exception {
        String[] seen = runUserFilter(withBearer(token(SECRET, "u1", List.of("SUPPORT", "ROLE_OTHER"), "org-a", 60_000)));

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(auth.getName()).isEqualTo("u1");
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactlyInAnyOrder("ROLE_SUPPORT", "ROLE_OTHER");
        assertThat(((CallerDetails) auth.getDetails()).tenantId()).isEqualTo("org-a");
        assertThat(seen[0]).isEqualTo("org-a");
        assertThat(MDC.get("tenantId")).isNull();
    }

    @Test
    void aTokenWithoutAnOrganizationHasNoTenantAndASingleRoleClaimIsRead() throws Exception {
        SecretKey key = Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8));
        String single = Jwts.builder().subject("u1").claim("role", "STAFF").expiration(new Date(System.currentTimeMillis() + 60_000)).signWith(key).compact();

        String[] seen = runUserFilter(withBearer(single));

        var auth = SecurityContextHolder.getContext().getAuthentication();
        assertThat(((CallerDetails) auth.getDetails()).tenantId()).isNull();
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_STAFF");
        assertThat(seen[0]).isNull();
    }

    @Test
    void theCrossOrganizationViewNeedsBothHeaders() throws Exception {
        MockHttpServletRequest both = withBearer(token(SECRET, "u1", List.of(), "org-a", 60_000));
        both.addHeader("X-Org-Wide", "true");
        both.addHeader("X-View-All-Organizations", "true");
        runUserFilter(both);
        assertThat(((CallerDetails) SecurityContextHolder.getContext().getAuthentication().getDetails()).allOrganizations()).isTrue();

        SecurityContextHolder.clearContext();
        MockHttpServletRequest one = withBearer(token(SECRET, "u1", List.of(), "org-a", 60_000));
        one.addHeader("X-View-All-Organizations", "true");
        runUserFilter(one);
        assertThat(((CallerDetails) SecurityContextHolder.getContext().getAuthentication().getDetails()).allOrganizations()).isFalse();
    }

    @Test
    void badExpiredWronglySignedOrServiceTokensDoNotAuthenticateAndAreCounted() throws Exception {
        runUserFilter(withBearer("garbage"));
        runUserFilter(withBearer(token("another-secret-another-secret-another-123", "u1", List.of(), "org-a", 60_000)));
        runUserFilter(withBearer(token(SECRET, "u1", List.of(), "org-a", -60_000)));
        runUserFilter(withBearer(token(SECRET, "svc", List.of("SERVICE"), "org-a", 60_000)));
        runUserFilter(withBearer(null));
        MockHttpServletRequest basic = new MockHttpServletRequest();
        basic.addHeader("Authorization", "Basic abc");
        runUserFilter(basic);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(meters.getMeters()).isNotEmpty();
    }

    private ServiceAuthenticationFilter service(String shared) {
        return new ServiceAuthenticationFilter(shared, jwt);
    }

    private boolean serviceAuthenticated(ServiceAuthenticationFilter filter, MockHttpServletRequest request) throws Exception {
        SecurityContextHolder.clearContext();
        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());
        return SecurityContextHolder.getContext().getAuthentication() != null;
    }

    @Test
    void theInternalChainAcceptsTheSharedTokenOrAServiceJwtOnly() throws Exception {
        MockHttpServletRequest shared = new MockHttpServletRequest();
        shared.addHeader("X-Rider-Service-Token", "shh");
        MockHttpServletRequest wrong = new MockHttpServletRequest();
        wrong.addHeader("X-Rider-Service-Token", "nope");

        assertThat(serviceAuthenticated(service("shh"), shared)).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication().getName()).isEqualTo("internal-service");
        assertThat(serviceAuthenticated(service("shh"), wrong)).isFalse();
        assertThat(serviceAuthenticated(service("shh"), new MockHttpServletRequest())).isFalse();
        assertThat(serviceAuthenticated(service(""), shared)).as("no configured token means no shared-token access").isFalse();
        assertThat(serviceAuthenticated(service(null), shared)).isFalse();
        assertThat(serviceAuthenticated(service("shh"), withBearer(token(SECRET, "wf", List.of("SERVICE"), null, 60_000)))).isTrue();
        assertThat(serviceAuthenticated(service("shh"), withBearer(token(SECRET, "u1", List.of("ADMIN"), "org-a", 60_000)))).isFalse();
        assertThat(serviceAuthenticated(service("shh"), withBearer("garbage"))).isFalse();
    }

    @Test
    void theCorrelationIdIsKeptOrMadeSetOnTheResponseAndClearedAfterwards() throws Exception {
        CorrelationIdFilter filter = new CorrelationIdFilter();
        String[] inside = new String[1];
        MockHttpServletRequest given = new MockHttpServletRequest();
        given.addHeader("X-Correlation-ID", "abc-123");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(given, response, (req, res) -> inside[0] = MDC.get("correlationId"));

        assertThat(inside[0]).isEqualTo("abc-123");
        assertThat(response.getHeader("X-Correlation-ID")).isEqualTo("abc-123");
        MockHttpServletResponse made = new MockHttpServletResponse();
        filter.doFilter(new MockHttpServletRequest(), made, (req, res) -> inside[0] = MDC.get("correlationId"));
        assertThat(inside[0]).isNotBlank().isEqualTo(made.getHeader("X-Correlation-ID"));
        assertThat(MDC.get("correlationId")).isNull();
    }

    @Test
    void anUnauthenticatedRequestIsAnswered401WithTheEnvelope() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();

        new FranchiseAuthenticationEntryPoint(new ObjectMapper().findAndRegisterModules()).commence(new MockHttpServletRequest(), response, null);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("\"success\":false").contains("UNAUTHENTICATED");
    }
}
