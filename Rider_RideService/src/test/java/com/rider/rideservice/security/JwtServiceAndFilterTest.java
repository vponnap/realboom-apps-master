package com.rider.rideservice.security;

import com.railcab.resilient.TenantIdPropagation;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.slf4j.MDC;
import org.springframework.mock.env.MockEnvironment;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;

import java.nio.charset.StandardCharsets;
import java.util.Date;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.doAnswer;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

class JwtServiceAndFilterTest {

    private static final String SECRET = "0123456789abcdef0123456789abcdef-secret";
    private final JwtService jwt = new JwtService(new JwtProperties(SECRET, 1), new MockEnvironment());

    @AfterEach
    void clean() {
        SecurityContextHolder.clearContext();
        MDC.clear();
    }

    @Test
    void propertiesValidateSecretAndDefaultExpiry() {
        assertThatThrownBy(() -> new JwtProperties(" ", 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties(null, 1)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new JwtProperties("short", 1)).hasMessageContaining("32");
        assertThat(new JwtProperties(SECRET, 0).expiryDays()).isEqualTo(30);
    }

    @Test
    void deployedProfileWithoutJwtSecretFailsFast() {
        MockEnvironment env = new MockEnvironment();
        env.setActiveProfiles("prod");
        assertThatThrownBy(() -> new JwtService(new JwtProperties(SECRET, 1), env))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("JWT_SECRET");
        env.setProperty("JWT_SECRET", "x");
        assertThat(new JwtService(new JwtProperties(SECRET, 1), env)).isNotNull();
    }

    @Test
    void generatedTokenRoundTrips() {
        String token = jwt.generateToken("u1", "CUSTOMER");
        assertThat(jwt.extractUserId(token)).isEqualTo("u1");
        assertThat(jwt.extractRole(token)).isEqualTo("CUSTOMER");
        assertThat(jwt.extractTenantId(token)).isNull();
        assertThat(jwt.isValid(token)).isTrue();
    }

    @Test
    void invalidTokensAreRejected() {
        assertThat(jwt.isValid("garbage")).isFalse();
        assertThat(jwt.isValid("")).isFalse();
        String foreign = Jwts.builder().subject("u").signWith(Keys.hmacShaKeyFor(
                "another-secret-another-secret-another".getBytes(StandardCharsets.UTF_8))).compact();
        assertThat(jwt.isValid(foreign)).isFalse();
    }

    private String tokenWithTenant(String tenant) {
        return Jwts.builder().subject("u9").claim(SecurityConstants.ROLE_CLAIM, "DRIVER")
                .claim(SecurityConstants.TENANT_CLAIM, tenant)
                .expiration(new Date(System.currentTimeMillis() + 60_000))
                .signWith(Keys.hmacShaKeyFor(SECRET.getBytes(StandardCharsets.UTF_8))).compact();
    }

    @Test
    void filterWithoutBearerLeavesRequestAnonymous() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest req = new MockHttpServletRequest();
        MockHttpServletResponse res = new MockHttpServletResponse();
        new JwtAuthenticationFilter(jwt).doFilter(req, res, chain);
        verify(chain).doFilter(req, res);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();

        req.addHeader("Authorization", "Basic abc");
        new JwtAuthenticationFilter(jwt).doFilter(req, res, chain);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void filterWithValidTokenSetsPrincipalAndTenantMdcDuringChainOnly() throws Exception {
        AtomicReference<String> mdcInChain = new AtomicReference<>();
        FilterChain chain = mock(FilterChain.class);
        doAnswer(i -> {
            mdcInChain.set(MDC.get(TenantIdPropagation.MDC_KEY));
            return null;
        }).when(chain).doFilter(any(), any());
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer " + tokenWithTenant(" org-a "));

        new JwtAuthenticationFilter(jwt).doFilter(req, new MockHttpServletResponse(), chain);

        var auth = SecurityContextHolder.getContext().getAuthentication();
        AuthPrincipal p = (AuthPrincipal) auth.getPrincipal();
        assertThat(p.userId()).isEqualTo("u9");
        assertThat(p.tenantId()).isEqualTo(" org-a ");
        assertThat(p.isDriver()).isTrue();
        assertThat(p.isCustomer()).isFalse();
        assertThat(auth.getAuthorities()).extracting(Object::toString)
                .containsExactly(SecurityConstants.ROLE_PREFIX + "DRIVER");
        assertThat(mdcInChain.get()).isEqualTo("org-a");
        assertThat(MDC.get(TenantIdPropagation.MDC_KEY)).isNull();
    }

    @Test
    void filterWithBadTokenStaysAnonymousButContinuesChain() throws Exception {
        FilterChain chain = mock(FilterChain.class);
        MockHttpServletRequest req = new MockHttpServletRequest();
        req.addHeader("Authorization", "Bearer not-a-jwt");
        MockHttpServletResponse res = new MockHttpServletResponse();
        new JwtAuthenticationFilter(jwt).doFilter(req, res, chain);
        verify(chain).doFilter(req, res);
        assertThat(SecurityContextHolder.getContext().getAuthentication()).isNull();
    }

    @Test
    void customerPrincipalAndTwoArgConstructor() {
        AuthPrincipal p = new AuthPrincipal("c", "CUSTOMER");
        assertThat(p.isCustomer()).isTrue();
        assertThat(p.tenantId()).isNull();
    }
}
