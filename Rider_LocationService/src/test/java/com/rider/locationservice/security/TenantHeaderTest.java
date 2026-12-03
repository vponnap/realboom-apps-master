package com.rider.locationservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

/** X-Tenant-Id is honoured only after the service token has been verified. */
class TenantHeaderTest {

    private final ServiceTokenAuthFilter filter = new ServiceTokenAuthFilter("s3cret", new ObjectMapper());

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private int call(String token, String tenantHeader) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/api/v1/internal/location/drivers/nearby");
        request.setRequestURI("/api/v1/internal/location/drivers/nearby");
        if (token != null) {
            request.addHeader(ServiceTokenAuthFilter.HEADER, token);
        }
        if (tenantHeader != null) {
            request.addHeader(TenantConstants.TENANT_HEADER, tenantHeader);
        }
        MockHttpServletResponse response = new MockHttpServletResponse();
        filter.doFilter(request, response, new MockFilterChain());
        return response.getStatus();
    }

    @Test
    void validTokenWithHeaderScopesTheCallToThatOrganization() throws Exception {
        assertThat(call("s3cret", " org-a ")).isEqualTo(200);

        TenantAccess.Scope scope = TenantAccess.scope();
        assertThat(scope.unrestricted()).isFalse();
        assertThat(scope.tenantId()).isEqualTo("org-a");
    }

    @Test
    void validTokenWithoutHeaderIsAnUnrestrictedServiceCaller() throws Exception {
        assertThat(call("s3cret", null)).isEqualTo(200);

        assertThat(TenantAccess.scope().unrestricted()).isTrue();
    }

    @Test
    void headerWithoutAValidTokenIsNeverTrusted() throws Exception {
        assertThat(call("wrong", "org-a")).isEqualTo(401);
        assertThat(call(null, "org-a")).isEqualTo(401);

        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }
}
