package com.matrimonial.api.config;

import com.matrimonial.api.domain.User;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.UamPrincipal;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import jakarta.servlet.FilterChain;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JwtAuthenticationFilterTest {

    private final UamTokenVerifier verifier = mock(UamTokenVerifier.class);
    private final UserRepository users = mock(UserRepository.class);
    private final JwtAuthenticationFilter filter = new JwtAuthenticationFilter(verifier, users);

    @AfterEach
    void clear() {
        SecurityContextHolder.clearContext();
    }

    private Authentication run(String authorization) throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        if (authorization != null) {
            request.addHeader("Authorization", authorization);
        }
        FilterChain chain = mock(FilterChain.class);
        filter.doFilter(request, new MockHttpServletResponse(), chain);
        verify(chain).doFilter(org.mockito.ArgumentMatchers.any(), org.mockito.ArgumentMatchers.any());
        return SecurityContextHolder.getContext().getAuthentication();
    }

    private static UamPrincipal principal(Instant issuedAt) {
        return new UamPrincipal("u1", List.of("CUSTOMER", "OPS"), issuedAt, "a@example.com", null);
    }

    @Test
    void aValidTokenAuthenticatesTheUserWithTheirRoles() throws Exception {
        when(verifier.verify("good")).thenReturn(Optional.of(principal(Instant.now())));
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").build()));

        Authentication authentication = run("Bearer good");

        assertThat(authentication.getName()).isEqualTo("u1");
        assertThat(authentication.getAuthorities()).extracting(Object::toString).containsExactlyInAnyOrder("ROLE_CUSTOMER", "ROLE_OPS");
    }

    @Test
    void theOrganizationAndFranchisesOfTheTokenAreAvailableToTheRequest() throws Exception {
        when(verifier.verify("fr")).thenReturn(Optional.of(new UamPrincipal("u1", List.of("OPS"), Instant.now(), "a@example.com", "org-a", List.of("fr-1"))));
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").build()));

        Authentication authentication = run("Bearer fr");

        assertThat(com.matrimonial.api.service.identity.CallerTenant.of(authentication)).isEqualTo("org-a");
        assertThat(com.matrimonial.api.service.identity.CallerFranchises.of(authentication)).containsExactly("fr-1");
    }

    @Test
    void aCallerInNoFranchiseHasNoFranchiseIds() throws Exception {
        when(verifier.verify("good")).thenReturn(Optional.of(principal(Instant.now())));
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").build()));

        Authentication authentication = run("Bearer good");

        assertThat(com.matrimonial.api.service.identity.CallerFranchises.of(authentication)).isEmpty();
        assertThat(com.matrimonial.api.service.identity.CallerTenant.of(authentication)).isNull();
        assertThat(com.matrimonial.api.service.identity.CallerFranchises.of(null)).isEmpty();
    }

    @Test
    void noHeaderOrAnInvalidTokenLeavesTheRequestUnauthenticated() throws Exception {
        assertThat(run(null)).isNull();

        when(verifier.verify("bad")).thenReturn(Optional.empty());
        assertThat(run("Bearer bad")).isNull();
    }

    @Test
    void aTokenIssuedBeforeTheUsersCutOffOrForAMissingUserIsRefused() throws Exception {
        Instant now = Instant.now();
        when(verifier.verify("old")).thenReturn(Optional.of(principal(now.minusSeconds(120))));
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").tokensValidAfter(now.minusSeconds(60)).build()));
        assertThat(run("Bearer old")).isNull();

        when(users.findById("u1")).thenReturn(Optional.empty());
        assertThat(run("Bearer old")).isNull();
    }

    @Test
    void aTokenIssuedAfterTheCutOffIsAccepted() throws Exception {
        Instant now = Instant.now();
        when(verifier.verify("fresh")).thenReturn(Optional.of(principal(now)));
        when(users.findById("u1")).thenReturn(Optional.of(User.builder().id("u1").tokensValidAfter(now.minusSeconds(60)).build()));

        assertThat(run("Bearer fresh")).isNotNull();
    }
}
