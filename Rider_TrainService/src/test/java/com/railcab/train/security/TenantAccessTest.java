package com.railcab.train.security;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;

import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;

/** Who is limited to which organization, and how the token's organization reaches the security context. */
class TenantAccessTest {

    private static final String SECRET = "train-test-secret-train-test-secret-123456";

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private static UsernamePasswordAuthenticationToken user(String tenantId, String authority) {
        UsernamePasswordAuthenticationToken auth = new UsernamePasswordAuthenticationToken("u1", null,
                List.of(new SimpleGrantedAuthority(authority)));
        auth.setDetails(tenantId);
        return auth;
    }

    @Test
    void anOrganizationUserIsLimitedToItsOrganizationAndUnownedRecords() {
        SecurityContextHolder.getContext().setAuthentication(user("org-a", "ROLE_USER"));

        assertThat(TenantAccess.scope().unrestricted()).isFalse();
        assertThat(TenantAccess.stamp()).isEqualTo("org-a");
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-b")).isFalse();
    }

    @Test
    void aUserWithoutAnOrganizationSeesUnownedRecordsOnly() {
        SecurityContextHolder.getContext().setAuthentication(user(null, "ROLE_USER"));

        assertThat(TenantAccess.scope().unrestricted()).isFalse();
        assertThat(TenantAccess.stamp()).isNull();
        assertThat(TenantAccess.canSee(null)).isTrue();
        assertThat(TenantAccess.canSee("org-a")).isFalse();
    }

    @Test
    void aServiceTokenWithoutAnOrganizationNoCallerAndAnAnonymousLinkAreNotLimited() {
        SecurityContextHolder.getContext().setAuthentication(user(null, "ROLE_SERVICE"));
        assertThat(TenantAccess.canSee("org-a")).isTrue();

        SecurityContextHolder.clearContext();
        assertThat(TenantAccess.canSee("org-a")).isTrue();
        assertThat(TenantAccess.stamp()).isNull();

        SecurityContextHolder.getContext().setAuthentication(new AnonymousAuthenticationToken("k", "anon",
                List.of(new SimpleGrantedAuthority("ROLE_ANONYMOUS"))));
        assertThat(TenantAccess.scope().unrestricted()).isTrue();
    }

    @Test
    void workOnAnotherThreadCarriesTheRequestersScope() {
        SecurityContextHolder.clearContext();

        String seen = TenantAccess.callAs(TenantAccess.userScope("org-a"), TenantAccess::stamp);
        boolean otherVisible = TenantAccess.callAs(TenantAccess.userScope("org-a"), () -> TenantAccess.canSee("org-b"));
        boolean unownedOnly = TenantAccess.callAs(TenantAccess.userScope(null), () -> TenantAccess.canSee("org-a"));

        assertThat(seen).isEqualTo("org-a");
        assertThat(otherVisible).isFalse();
        assertThat(unownedOnly).isFalse();
        assertThat(TenantAccess.scope().unrestricted()).isTrue(); // restored afterwards
    }

    @Test
    void theTokensOrganizationClaimBecomesTheSessionsOrganization() throws Exception {
        JwtService jwt = new JwtService(new com.railcab.train.config.TrainSecurityProperties(SECRET, "cb"));
        JwtAuthenticationFilter filter = new JwtAuthenticationFilter(jwt, new SimpleMeterRegistry());
        String token = Jwts.builder().subject("u1").claim("roles", List.of("USER")).claim("tenantId", "org-a")
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes())).compact();
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("Authorization", "Bearer " + token);

        filter.doFilter(request, new MockHttpServletResponse(), new MockFilterChain());

        assertThat(TenantAccess.stamp()).isEqualTo("org-a");
        assertThat(TenantAccess.canSee("org-b")).isFalse();
    }
}
