package com.railcab.reports.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import jakarta.servlet.FilterChain;

/** The service-token filter of {@code /api/v1/reports/internal/**}: who it lets in, as whom, and what it ignores. */
class InternalServiceAuthFilterTest {

    private static final String PATH = "/api/v1/reports/internal/readiness";

    private static MockHttpServletRequest request(String path, String token, String name) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        if (token != null) {
            request.addHeader("X-Rider-Service-Token", token);
        }
        if (name != null) {
            request.addHeader("X-Rider-Service-Name", name);
        }
        return request;
    }

    private static Authentication run(InternalServiceAuthFilter filter, MockHttpServletRequest request,
            MockHttpServletResponse response) throws Exception {
        AtomicReference<Authentication> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> seen.set(SecurityContextHolder.getContext().getAuthentication());
        filter.doFilter(request, response, chain);
        return seen.get();
    }

    @Test
    void validTokenAuthenticatesAsANamedServiceWithOnlyTheServiceAuthority() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter(new InternalAuthProperties("secret-token"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        Authentication auth = run(filter, request(PATH, "secret-token", "Rider UAM!"), response);
        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(auth).isNotNull();
        ReportsPrincipal principal = (ReportsPrincipal) auth.getPrincipal();
        assertThat(principal.userId()).isEqualTo("SERVICE:rideruam");
        assertThat(principal.roles()).containsExactly("SERVICE");
        assertThat(principal.hasTenant()).isFalse();
        assertThat(principal.elevated()).isFalse();
        assertThat(auth.getAuthorities()).extracting(Object::toString).containsExactly("ROLE_SERVICE");
        // the context is cleared afterwards
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void serviceNameFallsBackAndIsCapped() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter(new InternalAuthProperties("t"));
        assertThat(((ReportsPrincipal) run(filter, request(PATH, "t", null), new MockHttpServletResponse())
                .getPrincipal()).userId()).isEqualTo("SERVICE:internal");
        assertThat(((ReportsPrincipal) run(filter, request(PATH, "t", "***"), new MockHttpServletResponse())
                .getPrincipal()).userId()).isEqualTo("SERVICE:internal");
        assertThat(((ReportsPrincipal) run(filter, request(PATH, "t", "a".repeat(80)), new MockHttpServletResponse())
                .getPrincipal()).userId()).isEqualTo("SERVICE:" + "a".repeat(40));
    }

    @Test
    void missingOrWrongTokenIs401AndNeverReachesTheController() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter(new InternalAuthProperties("secret-token"));
        for (String token : new String[] { null, "wrong", "" }) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            assertThat(run(filter, request(PATH, token, null), response)).isNull();
            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getContentAsString()).contains("\"success\":false");
        }
    }

    @Test
    void withoutAConfiguredTokenEveryInternalCallIs401() throws Exception {
        InternalServiceAuthFilter filter = new InternalServiceAuthFilter(new InternalAuthProperties(""));
        MockHttpServletResponse response = new MockHttpServletResponse();
        run(filter, request(PATH, "", null), response);
        assertThat(response.getStatus()).isEqualTo(401);
    }

    @Test
    void handlesOnlyTheInternalPaths() throws Exception {
        assertThat(InternalServiceAuthFilter.isInternalPath(PATH)).isTrue();
        assertThat(InternalServiceAuthFilter.isInternalPath("/api/v1/reports/internal")).isTrue();
        assertThat(InternalServiceAuthFilter.isInternalPath("/api/v1/reports/internalx")).isFalse();
        assertThat(InternalServiceAuthFilter.isInternalPath("/api/v1/reports/template-config")).isFalse();
        assertThat(InternalServiceAuthFilter.isInternalPath(null)).isFalse();
        // a dispatcher mapped so the path lands in pathInfo (as in MockMvc) is recognised too
        MockHttpServletRequest viaPathInfo = new MockHttpServletRequest("GET", PATH);
        viaPathInfo.setServletPath("");
        viaPathInfo.setPathInfo(PATH);
        assertThat(InternalServiceAuthFilter.isInternalRequest(viaPathInfo)).isTrue();
        MockHttpServletRequest neither = new MockHttpServletRequest("GET", "/");
        neither.setServletPath(null);
        assertThat(InternalServiceAuthFilter.isInternalRequest(neither)).isFalse();

        InternalServiceAuthFilter filter = new InternalServiceAuthFilter(new InternalAuthProperties("t"));
        MockHttpServletResponse response = new MockHttpServletResponse();
        // a user path passes through untouched (GatewayAuthFilter decides there)
        assertThat(run(filter, request("/api/v1/reports/template-config/getAll", null, null), response)).isNull();
        assertThat(response.getStatus()).isEqualTo(200);
    }
}
