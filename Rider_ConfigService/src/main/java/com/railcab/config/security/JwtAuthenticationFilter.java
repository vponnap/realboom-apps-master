package com.railcab.config.security;

import org.springframework.http.HttpHeaders;
import java.io.IOException;
import java.util.Set;
import java.util.stream.Collectors;

import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.railcab.resilient.TenantIdPropagation;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Authenticates an admin/public-chain request from its {@code Authorization: Bearer} token. An unusable token
 * never escapes the filter: the request continues unauthenticated, so protected endpoints answer 401 and public
 * ones keep working. Tokens minted for services (role SERVICE) are NOT accepted here: they belong to the
 * internal chain only. Not a Spring bean on purpose: it is added to the admin filter chain by
 * {@link SecurityConfig}, so it never runs on the internal chain.
 */
public class JwtAuthenticationFilter extends OncePerRequestFilter {
    private final JwtService jwtService;
    private final MeterRegistry meterRegistry;

    public JwtAuthenticationFilter(JwtService jwtService, MeterRegistry meterRegistry) {
        this.jwtService = jwtService;
        this.meterRegistry = meterRegistry;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        String tenantId = null;
        if (header != null && header.startsWith(TenantConstants.BEARER_PREFIX)) {
            try {
                Claims claims = jwtService.parse(header.substring(TenantConstants.BEARER_PREFIX.length()));
                if (TokenRoles.isService(claims)) {
                    meterRegistry.counter(TenantConstants.JWT_FAILURE_METRIC, TenantConstants.METRIC_REASON_TAG,
                            TenantConstants.SERVICE_TOKEN_ON_USER_API).increment();
                } else {
                    Set<SimpleGrantedAuthority> authorities = TokenRoles.of(claims).stream()
                            .map(role -> role.startsWith(TenantConstants.ROLE_PREFIX) ? role : TenantConstants.ROLE_PREFIX + role)
                            .map(SimpleGrantedAuthority::new)
                            .collect(Collectors.toSet());
                    tenantId = jwtService.extractTenantId(claims);
                    var auth = new UsernamePasswordAuthenticationToken(
                            new AuthPrincipal(claims.getSubject(), tenantId, false), null, authorities);
                    SecurityContextHolder.getContext().setAuthentication(auth);
                }
            } catch (JwtException | IllegalArgumentException e) {
                meterRegistry.counter(TenantConstants.JWT_FAILURE_METRIC, TenantConstants.METRIC_REASON_TAG,
                        e.getClass().getSimpleName()).increment();
                SecurityContextHolder.clearContext();
            }
        }
        if (tenantId != null && !tenantId.isBlank()) {
            MDC.put(TenantIdPropagation.MDC_KEY, tenantId);
        }
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }
}
