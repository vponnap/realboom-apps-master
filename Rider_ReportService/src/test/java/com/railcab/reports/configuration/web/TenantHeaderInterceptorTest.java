package com.railcab.reports.configuration.web;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

class TenantHeaderInterceptorTest {

    private final TenantHeaderInterceptor interceptor = new TenantHeaderInterceptor();

    private boolean handle(MockHttpServletRequest request, MockHttpServletResponse response) throws Exception {
        return interceptor.preHandle(request, response, new Object());
    }

    @Test
    void documentationAndNonApiPathsNeedNoTenant() throws Exception {
        for (String uri : new String[] { "/api-docs/x", "/swagger-ui/index.html", "/health", "/other" }) {
            MockHttpServletResponse response = new MockHttpServletResponse();
            assertThat(handle(new MockHttpServletRequest("GET", uri), response)).isTrue();
            assertThat(response.getStatus()).isEqualTo(200);
        }
    }

    @Test
    void apiCallsWithoutAnyTenantAreRejected() throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/reports/x");
        request.addHeader("X-Tenant-Id", " ");
        request.setAttribute("authTenantId", " ");

        assertThat(handle(request, response)).isFalse();
        assertThat(response.getStatus()).isEqualTo(400);
        assertThat(response.getContentAsString()).contains("X-Tenant-Id");
        assertThat(handle(new MockHttpServletRequest("GET", "/api/v1/reports/x"), new MockHttpServletResponse()))
                .isFalse();
    }

    @Test
    void theTokenTenantIsUsedWhenNoHeaderIsSentAndMismatchesAreForbidden() throws Exception {
        MockHttpServletRequest fromToken = new MockHttpServletRequest("GET", "/api/v1/reports/x");
        fromToken.setAttribute("authTenantId", "t1");
        assertThat(handle(fromToken, new MockHttpServletResponse())).isTrue();

        MockHttpServletRequest matching = new MockHttpServletRequest("GET", "/api/v1/reports/x");
        matching.addHeader("X-Tenant-Id", "t1");
        matching.setAttribute("authTenantId", "t1");
        assertThat(handle(matching, new MockHttpServletResponse())).isTrue();

        MockHttpServletRequest headerOnly = new MockHttpServletRequest("GET", "/api/v1/reports/x");
        headerOnly.addHeader("X-Tenant-Id", "t1");
        assertThat(handle(headerOnly, new MockHttpServletResponse())).isTrue();

        MockHttpServletRequest mismatch = new MockHttpServletRequest("GET", "/api/v1/reports/x");
        mismatch.addHeader("X-Tenant-Id", "t2");
        mismatch.setAttribute("authTenantId", "t1");
        MockHttpServletResponse response = new MockHttpServletResponse();
        assertThat(handle(mismatch, response)).isFalse();
        assertThat(response.getStatus()).isEqualTo(403);
    }
}
