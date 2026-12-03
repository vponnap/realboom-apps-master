package com.rider.dispatchservice.security;

import com.railcab.resilient.TenantIdPropagation;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/** The forwarded organization is honoured only with a valid service token. */
class ServiceAuthenticationFilterTest {

    private final ServiceAuthenticationFilter filter = new ServiceAuthenticationFilter("secret");

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    private AuthPrincipal run(String token, String tenant, AtomicReference<String> mdcSeen) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (token != null) request.addHeader("X-Rider-Service-Token", token);
        if (tenant != null) request.addHeader("X-Tenant-Id", tenant);
        AtomicReference<AuthPrincipal> seen = new AtomicReference<>();
        FilterChain chain = (req, res) -> {
            var auth = SecurityContextHolder.getContext().getAuthentication();
            seen.set(auth == null ? null : (AuthPrincipal) auth.getPrincipal());
            mdcSeen.set(MDC.get(TenantIdPropagation.MDC_KEY));
        };
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        return seen.get();
    }

    @Test
    void validTokenHonoursTheForwardedOrganizationAndExposesItToOutboundCalls() throws Exception {
        AtomicReference<String> mdc = new AtomicReference<>();
        AuthPrincipal principal = run("secret", " org-a ", mdc);

        assertThat(principal.role()).isEqualTo(AuthPrincipal.SERVICE_ROLE);
        assertThat(principal.tenantId()).isEqualTo("org-a");
        assertThat(mdc.get()).isEqualTo("org-a");
        assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isNull();
    }

    @Test
    void validTokenWithoutHeaderIsAnUnrestrictedServiceCaller() throws Exception {
        AuthPrincipal principal = run("secret", null, new AtomicReference<>());

        assertThat(principal.tenantId()).isNull();
    }

    @Test
    void headerWithoutAValidTokenIsIgnored() throws Exception {
        AtomicReference<String> mdc = new AtomicReference<>();

        assertThat(run("wrong", "org-a", mdc)).isNull();
        assertThat(run(null, "org-a", mdc)).isNull();
        assertThat(mdc.get()).isNull();
    }
}
