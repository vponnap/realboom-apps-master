package com.rider.pricingservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.TenantIdPropagation;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

class JwtAuthFilterTest {

    private final JwtAuthFilter filter = new JwtAuthFilter(
            new JwtService(new JwtProperties(JwtServiceTest.SECRET, 1)), new ObjectMapper());

    private static MockHttpServletRequest request(String path) {
        MockHttpServletRequest r = new MockHttpServletRequest("GET", path);
        r.setServletPath(path);
        return r;
    }

    @Test
    void publicAndInternalPathsAreNotFiltered() {
        assertThat(filter.shouldNotFilter(request("/api/v1/pricing/health"))).isTrue();
        assertThat(filter.shouldNotFilter(request("/actuator/health"))).isTrue();
        assertThat(filter.shouldNotFilter(request("/swagger-ui/index.html"))).isTrue();
        assertThat(filter.shouldNotFilter(request("/api/v1/internal/pricing/estimate"))).isTrue();
        assertThat(filter.shouldNotFilter(request("/api/v1/pricing/estimate"))).isFalse();
        assertThat(filter.shouldNotFilter(request("/actuatorX"))).isFalse();
    }

    @Test
    void missingOrNonBearerHeaderIs401() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request("/api/v1/pricing/estimate"), response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("Authentication required");
        assertThat(chain.getRequest()).isNull();

        MockHttpServletRequest basic = request("/api/v1/pricing/estimate");
        basic.addHeader("Authorization", "Basic abc");
        MockHttpServletResponse r2 = new MockHttpServletResponse();
        filter.doFilter(basic, r2, new MockFilterChain());
        assertThat(r2.getStatus()).isEqualTo(401);
    }

    @Test
    void invalidTokenIs401() throws Exception {
        MockHttpServletRequest req = request("/api/v1/pricing/estimate");
        req.addHeader("Authorization", "Bearer garbage");
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(req, response, chain);

        assertThat(response.getStatus()).isEqualTo(401);
        assertThat(response.getContentAsString()).contains("Invalid or expired");
        assertThat(chain.getRequest()).isNull();
    }

    @Test
    void validTokenSetsPrincipalAndTenantForTheChainThenClearsIt() throws Exception {
        MockHttpServletRequest req = request("/api/v1/pricing/estimate");
        req.addHeader("Authorization", "Bearer " + JwtServiceTest.token(JwtServiceTest.SECRET, "org-a", 60_000));
        AtomicReference<String> mdcSeen = new AtomicReference<>();
        FilterChain chain = (rq, rs) -> mdcSeen.set(MDC.get(TenantIdPropagation.MDC_KEY));

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        AuthPrincipal principal = (AuthPrincipal) req.getAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE);
        assertThat(principal.userId()).isEqualTo("user-1");
        assertThat(principal.role()).isEqualTo("ADMIN");
        assertThat(principal.tenantId()).isEqualTo("org-a");
        assertThat(mdcSeen.get()).isEqualTo("org-a");
        assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isNull();
    }

    @Test
    void tokenWithoutTenantLeavesMdcUntouched() throws Exception {
        MockHttpServletRequest req = request("/api/v1/pricing/estimate");
        req.addHeader("Authorization", "Bearer " + JwtServiceTest.token(JwtServiceTest.SECRET, null, 60_000));
        AtomicReference<String> mdcSeen = new AtomicReference<>("unset");
        FilterChain chain = (rq, rs) -> mdcSeen.set(MDC.get(TenantIdPropagation.MDC_KEY));

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        assertThat(mdcSeen.get()).isNull();
        assertThat(((AuthPrincipal) req.getAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE)).tenantId()).isNull();
    }
}
