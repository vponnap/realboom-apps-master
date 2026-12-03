package com.railcab.wallet.config.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

import static com.railcab.wallet.config.security.SecurityConstants.*;

/**
 * Authenticates a user-API request from its {@code Authorization: Bearer} UAM token. The principal is a
 * {@link WalletPrincipal} with the subject, roles, {@code apps} and {@code tenantId} claims. An unusable token never
 * escapes: the request continues unauthenticated and protected endpoints answer 401. Service credentials (a JWT with
 * role SERVICE, or the {@code X-Rider-Service-Token} header) are NOT accepted here; they belong to the internal chain
 * only. Not a Spring bean on purpose (it would otherwise run on every chain).
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final MeterRegistry meterRegistry;
    private final String defaultTenant;

    public JwtAuthenticationFilter(JwtService jwtService, MeterRegistry meterRegistry, String defaultTenant) {
        this.jwtService = jwtService;
        this.meterRegistry = meterRegistry;
        this.defaultTenant = defaultTenant;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(AUTHORIZATION_HEADER);
        if (header != null && header.startsWith(BEARER_PREFIX)) {
            try {
                Claims claims = jwtService.parse(header.substring(BEARER_PREFIX.length()));
                if (TokenClaims.isService(claims) || claims.getSubject() == null || claims.getSubject().isBlank()) {
                    meterRegistry.counter(JWT_FAILURE_METRIC, METRIC_REASON_TAG, SERVICE_TOKEN_ON_USER_API).increment();
                } else {
                    List<String> roles = TokenClaims.roles(claims);
                    WalletPrincipal principal = new WalletPrincipal(claims.getSubject(), roles,
                            TokenClaims.apps(claims), TokenClaims.tenant(claims, defaultTenant), false,
                            TokenClaims.franchiseIds(claims));
                    List<SimpleGrantedAuthority> authorities = roles.stream()
                            .map(r -> new SimpleGrantedAuthority(ROLE_PREFIX + r)).toList();
                    SecurityContextHolder.getContext().setAuthentication(
                            new UsernamePasswordAuthenticationToken(principal, null, authorities));
                }
            } catch (JwtException | IllegalArgumentException e) {
                meterRegistry.counter(JWT_FAILURE_METRIC, METRIC_REASON_TAG, e.getClass().getSimpleName()).increment();
                SecurityContextHolder.clearContext();
            }
        }
        chain.doFilter(request, response);
    }
}
