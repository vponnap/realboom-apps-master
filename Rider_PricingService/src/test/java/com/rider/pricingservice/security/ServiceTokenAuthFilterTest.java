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

class ServiceTokenAuthFilterTest {

    private static final String PATH = "/api/v1/internal/pricing/estimate";

    private static MockHttpServletRequest request(String path, String token) {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", path);
        r.setServletPath(path);
        if (token != null) {
            r.addHeader(TenantConstants.SERVICE_TOKEN_HEADER, token);
        }
        return r;
    }

    @Test
    void onlyInternalPathsAreFiltered() {
        ServiceTokenAuthFilter filter = new ServiceTokenAuthFilter("s3cret", new ObjectMapper());
        assertThat(filter.shouldNotFilter(request(PATH, null))).isFalse();
        assertThat(filter.shouldNotFilter(request("/api/v1/internal", null))).isFalse();
        assertThat(filter.shouldNotFilter(request("/api/v1/pricing/estimate", null))).isTrue();
        assertThat(filter.shouldNotFilter(request("/api/v1/internalx", null))).isTrue();
    }

    @Test
    void isInternalPathFallsBackToRequestUriMinusContextPath() {
        MockHttpServletRequest r = new MockHttpServletRequest("POST", "/ctx" + PATH);
        r.setContextPath("/ctx");
        assertThat(ServiceTokenAuthFilter.isInternalPath(r)).isTrue();
        MockHttpServletRequest noCtx = new MockHttpServletRequest("POST", PATH);
        assertThat(ServiceTokenAuthFilter.isInternalPath(noCtx)).isTrue();
    }

    @Test
    void wrongMissingOrUnconfiguredTokenIs401() throws Exception {
        String[][] cases = {{"s3cret", null}, {"s3cret", "wrong"}, {"", "x"}, {null, "x"}};
        for (String[] c : cases) {
            ServiceTokenAuthFilter filter = new ServiceTokenAuthFilter(c[0], new ObjectMapper());
            MockHttpServletResponse response = new MockHttpServletResponse();
            MockFilterChain chain = new MockFilterChain();

            filter.doFilter(request(PATH, c[1]), response, chain);

            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getContentAsString()).contains("Invalid or missing service token");
            assertThat(chain.getRequest()).isNull();
        }
    }

    @Test
    void validTokenSetsServicePrincipalAndHonoursTenantHeader() throws Exception {
        ServiceTokenAuthFilter filter = new ServiceTokenAuthFilter("s3cret", new ObjectMapper());
        MockHttpServletRequest req = request(PATH, "s3cret");
        req.addHeader(TenantConstants.TENANT_HEADER, "  org-b ");
        AtomicReference<String> mdc = new AtomicReference<>();
        FilterChain chain = (rq, rs) -> mdc.set(MDC.get(TenantIdPropagation.MDC_KEY));

        filter.doFilter(req, new MockHttpServletResponse(), chain);

        AuthPrincipal p = (AuthPrincipal) req.getAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE);
        assertThat(p.isService()).isTrue();
        assertThat(p.userId()).isEqualTo(TenantConstants.INTERNAL_SERVICE_USER_ID);
        assertThat(p.tenantId()).isEqualTo("org-b");
        assertThat(mdc.get()).isEqualTo("org-b");
        assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isNull();
    }

    @Test
    void blankTenantHeaderMeansNoOrganization() throws Exception {
        ServiceTokenAuthFilter filter = new ServiceTokenAuthFilter("s3cret", new ObjectMapper());
        MockHttpServletRequest req = request(PATH, "s3cret");
        req.addHeader(TenantConstants.TENANT_HEADER, "   ");

        filter.doFilter(req, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(((AuthPrincipal) req.getAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE)).tenantId()).isNull();
    }
}
