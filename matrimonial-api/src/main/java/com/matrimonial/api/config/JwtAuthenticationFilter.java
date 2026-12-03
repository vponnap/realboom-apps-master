package com.matrimonial.api.config;

import org.springframework.http.HttpHeaders;
import com.matrimonial.api.util.SecurityConstants;
import com.matrimonial.api.domain.DomainEnums;
import com.matrimonial.api.repository.UserRepository;
import com.matrimonial.api.service.identity.CallerSession;
import com.matrimonial.api.service.identity.UamPrincipal;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

/**
 * Authenticates a request from its Rider_UAM access token. Sign-in, refresh and sessions are UAM's; this filter only
 * verifies the token and applies this app's own revocation cut-off ("log out everywhere" and account deletion set
 * {@code User.tokensValidAfter}).
 */
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final UamTokenVerifier tokenVerifier;
    private final UserRepository userRepository;

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request,
                                    @NonNull HttpServletResponse response,
                                    @NonNull FilterChain filterChain) throws ServletException, IOException {
        String authHeader = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (authHeader != null && authHeader.startsWith(SecurityConstants.BEARER_PREFIX)) {
            tokenVerifier.verify(authHeader.substring(SecurityConstants.BEARER_PREFIX.length()))
                    .filter(this::isNotRevoked)
                    .ifPresent(principal -> {
                        List<GrantedAuthority> authorities = principal.roles().stream()
                                .map(role -> (GrantedAuthority) new SimpleGrantedAuthority(SecurityConstants.ROLE_PREFIX + role))
                                .toList();
                        UsernamePasswordAuthenticationToken authentication =
                                new UsernamePasswordAuthenticationToken(principal.userId(), null, authorities);
                        // the organization of the session, read back with CallerTenant
                        authentication.setDetails(new CallerSession(principal.tenantId(), principal.franchiseIds(), principal.agentOnly()));
                        SecurityContextHolder.getContext().setAuthentication(authentication);
                    });
        }
        filterChain.doFilter(request, response);
    }

    /** A token issued before the user's cut-off is rejected even though it is still valid; so is any token of a deleted account, and a missing user counts as revoked. */
    private boolean isNotRevoked(UamPrincipal principal) {
        return userRepository.findById(principal.userId())
                .map(user -> user.getAccountStatus() != DomainEnums.AccountStatus.DELETED
                        && (user.getTokensValidAfter() == null || !principal.issuedAt().isBefore(user.getTokensValidAfter())))
                .orElse(false);
    }
}
