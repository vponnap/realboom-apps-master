package com.railcab.reports.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.concurrent.atomic.AtomicReference;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import com.railcab.reports.security.ReportsSecurityProperties.UnresolvedRestrictionPolicy;
import com.railcab.reports.tenant.TenantContext;

import jakarta.servlet.http.HttpServletRequest;

class GatewayAuthFilterTest {

    private static final String KEY = "forward-key";

    private final GatewayAuthFilter filter = new GatewayAuthFilter(
            new ReportsSecurityProperties(KEY, UnresolvedRestrictionPolicy.DENY));

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
        TenantContext.clear();
    }

    private static MockHttpServletRequest request(String path) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", path);
        request.setServletPath(path);
        return request;
    }

    private MockHttpServletResponse run(MockHttpServletRequest request, AtomicReference<ReportsPrincipal> seen)
            throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain() {
            @Override
            public void doFilter(jakarta.servlet.ServletRequest req, jakarta.servlet.ServletResponse res)
                    throws java.io.IOException, jakarta.servlet.ServletException {
                var auth = SecurityContextHolder.getContext().getAuthentication();
                seen.set(auth == null ? null : (ReportsPrincipal) auth.getPrincipal());
                super.doFilter(req, res);
            }
        };
        filter.doFilter(request, response, chain);
        return response;
    }

    @Test
    void requestsWithTheForwardKeyAndUserAreAuthenticatedForTheirDuration() throws Exception {
        MockHttpServletRequest request = request("/api/v1/reports/x");
        request.addHeader("X-Gateway-Token", KEY);
        request.addHeader("X-User-Id", " u1 ");
        request.addHeader("X-User-Roles", "ADMIN, ,OPS");
        request.addHeader("X-User-Role", "ADMIN");
        request.addHeader("X-Tenant-Id", " t1 ");
        request.addHeader("X-User-Elevated", "true");
        AtomicReference<ReportsPrincipal> seen = new AtomicReference<>();

        MockHttpServletResponse response = run(request, seen);

        assertThat(response.getStatus()).isEqualTo(200);
        assertThat(seen.get().userId()).isEqualTo("u1");
        assertThat(seen.get().roles()).containsExactly("ADMIN", "OPS");
        assertThat(seen.get().tenantId()).isEqualTo("t1");
        assertThat(seen.get().elevated()).isTrue();
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
        assertThat(TenantContext.currentTenantId()).isEmpty();
    }

    @Test
    void aSingleRoleHeaderAndMissingTenantAreHandled() throws Exception {
        MockHttpServletRequest request = request("/api/v1/reports/x");
        request.addHeader("X-Gateway-Token", KEY);
        request.addHeader("X-User-Id", "u1");
        request.addHeader("X-User-Role", " OPS ");
        AtomicReference<ReportsPrincipal> seen = new AtomicReference<>();
        run(request, seen);
        assertThat(seen.get().roles()).containsExactly("OPS");
        assertThat(seen.get().tenantId()).isNull();
        assertThat(seen.get().elevated()).isFalse();

        MockHttpServletRequest noRole = request("/api/v1/reports/x");
        noRole.addHeader("X-Gateway-Token", KEY);
        noRole.addHeader("X-User-Id", "u1");
        run(noRole, seen);
        assertThat(seen.get().roles()).isEmpty();
    }

    @Test
    void wrongKeysOrMissingUsersAreRejected() throws Exception {
        AtomicReference<ReportsPrincipal> seen = new AtomicReference<>();

        MockHttpServletRequest noKey = request("/api/v1/reports/x");
        noKey.addHeader("X-User-Id", "u1");
        MockHttpServletRequest wrongKey = request("/api/v1/reports/x");
        wrongKey.addHeader("X-Gateway-Token", "nope");
        wrongKey.addHeader("X-User-Id", "u1");
        MockHttpServletRequest noUser = request("/api/v1/reports/x");
        noUser.addHeader("X-Gateway-Token", KEY);
        MockHttpServletRequest blankUser = request("/api/v1/reports/x");
        blankUser.addHeader("X-Gateway-Token", KEY);
        blankUser.addHeader("X-User-Id", " ");

        for (MockHttpServletRequest rejected : new MockHttpServletRequest[] { noKey, wrongKey, noUser, blankUser }) {
            MockHttpServletResponse response = run(rejected, seen);
            assertThat(response.getStatus()).isEqualTo(401);
            assertThat(response.getContentAsString()).contains("Unauthorized");
        }
        assertThat(seen.get()).isNull();
    }

    @Test
    void documentationActuatorInternalAndPreflightPathsSkipTheFilter() throws Exception {
        AtomicReference<ReportsPrincipal> seen = new AtomicReference<>();

        for (String path : new String[] { "/api/v1/reports/actuator/health", "/v3/api-docs", "/swagger-ui/index.html",
                "/api/v1/reports/internal/ping" }) {
            assertThat(run(request(path), seen).getStatus()).isEqualTo(200);
        }
        MockHttpServletRequest preflight = new MockHttpServletRequest("OPTIONS", "/api/v1/reports/x");
        preflight.setServletPath("/api/v1/reports/x");
        preflight.addHeader("Access-Control-Request-Method", "POST");
        assertThat(run(preflight, seen).getStatus()).isEqualTo(200);

        MockHttpServletRequest plainOptions = new MockHttpServletRequest("OPTIONS", "/api/v1/reports/x");
        plainOptions.setServletPath("/api/v1/reports/x");
        assertThat(run(plainOptions, seen).getStatus()).isEqualTo(401);
        HttpServletRequest unused = plainOptions;
        assertThat(unused).isNotNull();
    }
}
