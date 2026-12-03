package com.railcab.wallet.config.security;

import jakarta.servlet.FilterChain;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import static org.assertj.core.api.Assertions.assertThat;

/** Which organization an internal service call acts for, and that the header is honoured only after the credential check. */
class ServiceTenantResolverTest {

    private static final String SECRET = "shared-service-secret-shared-service-secret";

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void jwtClaimWinsOverHeaderAndDefault() {
        assertThat(ServiceTenantResolver.resolve("org-a", "org-b", "default")).isEqualTo("org-a");
    }

    @Test
    void headerIsUsedWhenThereIsNoClaim() {
        assertThat(ServiceTenantResolver.resolve(null, " org-b ", "default")).isEqualTo("org-b");
        assertThat(ServiceTenantResolver.resolve(" ", "org-b", "default")).isEqualTo("org-b");
    }

    @Test
    void defaultTenantWhenNothingIsNamed() {
        assertThat(ServiceTenantResolver.resolve(null, null, "default")).isEqualTo("default");
        assertThat(ServiceTenantResolver.resolve(null, "  ", "default")).isEqualTo("default");
    }

    @Test
    void malformedHeaderIsRejected() {
        assertThat(ServiceTenantResolver.resolve(null, "a b", "default")).isNull();
        assertThat(ServiceTenantResolver.resolve(null, "x'; drop", "default")).isNull();
        assertThat(ServiceTenantResolver.resolve(null, "x".repeat(65), "default")).isNull();
    }

    @Test
    void filterAppliesHeaderOnlyAfterTheServiceTokenMatches() throws Exception {
        ServiceAuthenticationFilter filter = new ServiceAuthenticationFilter(SECRET, null, "default");
        FilterChain chain = (req, res) -> { };

        MockHttpServletRequest ok = new MockHttpServletRequest();
        ok.addHeader(SecurityConstants.SERVICE_TOKEN_HEADER, SECRET);
        ok.addHeader(SecurityConstants.TENANT_HEADER, "org-7");
        filter.doFilter(ok, new MockHttpServletResponse(), chain);
        WalletPrincipal principal = (WalletPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(principal.tenantId()).isEqualTo("org-7");
        assertThat(principal.service()).isTrue();

        // wrong credential: header is ignored and nobody is authenticated
        SecurityContextHolder.clearContext();
        MockHttpServletRequest bad = new MockHttpServletRequest();
        bad.addHeader(SecurityConstants.SERVICE_TOKEN_HEADER, "wrong");
        bad.addHeader(SecurityConstants.TENANT_HEADER, "org-7");
        filter.doFilter(bad, new MockHttpServletResponse(), chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void creditEndpointsRefuseAServiceCallThatNamesNoOrganization() throws Exception {
        ServiceAuthenticationFilter filter = new ServiceAuthenticationFilter(SECRET, null, "default");
        for (String path : SecurityConstants.TENANT_REQUIRED_INTERNAL_PATHS) {
            SecurityContextHolder.clearContext();
            MockHttpServletRequest request = new MockHttpServletRequest("POST", path);
            request.addHeader(SecurityConstants.SERVICE_TOKEN_HEADER, SECRET);
            MockHttpServletResponse response = new MockHttpServletResponse();
            boolean[] chained = {false};
            filter.doFilter(request, response, (req, res) -> chained[0] = true);
            assertThat(response.getStatus()).as(path).isEqualTo(HttpServletResponse.SC_BAD_REQUEST);
            assertThat(chained[0]).as(path).isFalse();
            assertThat(response.getContentAsString()).as(path).contains("\"errorCode\":\"TENANT_REQUIRED\"");
            assertThat(SecurityContextHolder.getContext().getAuthentication()).as(path).isNull();
        }
    }

    @Test
    void creditEndpointsAcceptAnExplicitOrganization_andOtherInternalEndpointsStillDefault() throws Exception {
        ServiceAuthenticationFilter filter = new ServiceAuthenticationFilter(SECRET, null, "default");
        MockHttpServletRequest named = new MockHttpServletRequest("POST", "/api/v1/wallet/internal/refund-credits");
        named.addHeader(SecurityConstants.SERVICE_TOKEN_HEADER, SECRET);
        named.addHeader(SecurityConstants.TENANT_HEADER, "org-9");
        filter.doFilter(named, new MockHttpServletResponse(), (req, res) -> { });
        assertThat(((WalletPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).tenantId())
                .isEqualTo("org-9");

        SecurityContextHolder.clearContext();
        MockHttpServletRequest consume = new MockHttpServletRequest("POST", "/api/v1/wallet/internal/consume");
        consume.addHeader(SecurityConstants.SERVICE_TOKEN_HEADER, SECRET);
        filter.doFilter(consume, new MockHttpServletResponse(), (req, res) -> { });
        assertThat(((WalletPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal()).tenantId())
                .isEqualTo("default");
    }

    @Test
    void filterFallsBackToDefaultAndAnswers400ForAMalformedHeader() throws Exception {
        ServiceAuthenticationFilter filter = new ServiceAuthenticationFilter(SECRET, null, "default");
        MockHttpServletRequest plain = new MockHttpServletRequest();
        plain.addHeader(SecurityConstants.SERVICE_TOKEN_HEADER, SECRET);
        filter.doFilter(plain, new MockHttpServletResponse(), (req, res) -> { });
        WalletPrincipal principal = (WalletPrincipal) SecurityContextHolder.getContext().getAuthentication().getPrincipal();
        assertThat(principal.tenantId()).isEqualTo("default");

        SecurityContextHolder.clearContext();
        MockHttpServletRequest malformed = new MockHttpServletRequest();
        malformed.addHeader(SecurityConstants.SERVICE_TOKEN_HEADER, SECRET);
        malformed.addHeader(SecurityConstants.TENANT_HEADER, "bad tenant!");
        MockHttpServletResponse response = new MockHttpServletResponse();
        boolean[] chained = {false};
        filter.doFilter(malformed, response, (req, res) -> chained[0] = true);
        assertThat(response.getStatus()).isEqualTo(HttpServletResponse.SC_BAD_REQUEST);
        assertThat(chained[0]).isFalse();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void franchiseCommissionsAndRideSettlementsNeverFallBackToTheDefaultOrganization() {
        assertThat(SecurityConstants.TENANT_REQUIRED_INTERNAL_PATHS)
                .contains("/api/v1/wallet/internal/franchise-commissions", "/api/v1/wallet/internal/ride-settlements");
    }
}
