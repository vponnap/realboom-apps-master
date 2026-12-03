package com.railcab.train.security;

import com.railcab.resilient.TenantIdPropagation;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.micrometer.core.instrument.MeterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Authenticates a request from its {@code Authorization: Bearer} token. An unusable token never
 * escapes the filter: the request continues unauthenticated, so protected endpoints answer 401 and
 * public ones keep working (same behaviour as Rider_UAM).
 */
@Component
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
        String tenant = null;
        if (header != null && header.startsWith(SecurityConstants.BEARER_PREFIX)) {
            try {
                Claims claims = jwtService.parse(header.substring(SecurityConstants.BEARER_PREFIX.length()));
                Set<SimpleGrantedAuthority> authorities = extractRoles(claims).stream()
                        .map(role -> role.startsWith(SecurityConstants.ROLE_PREFIX) ? role : SecurityConstants.ROLE_PREFIX + role)
                        .map(SimpleGrantedAuthority::new)
                        .collect(Collectors.toSet());
                var auth = new UsernamePasswordAuthenticationToken(claims.getSubject(), null, authorities);
                Object tenantId = claims.get(TenantConstants.TENANT_CLAIM);
                tenant = tenantId == null || String.valueOf(tenantId).isBlank() ? null : String.valueOf(tenantId);
                auth.setDetails(tenant);
                SecurityContextHolder.getContext().setAuthentication(auth);
            } catch (JwtException | IllegalArgumentException e) {
                meterRegistry.counter(SecurityConstants.JWT_FAILURE_METRIC, SecurityConstants.METRIC_REASON_TAG, e.getClass().getSimpleName()).increment();
                SecurityContextHolder.clearContext();
            }
        }
        if (tenant != null) {
            MDC.put(TenantIdPropagation.MDC_KEY, tenant);
        }
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }

    private List<String> extractRoles(Claims claims) {
        Object roles = claims.get(SecurityConstants.ROLES_CLAIM);
        if (roles instanceof List<?> list) {
            return list.stream().map(String::valueOf).toList();
        }
        Object role = claims.get(SecurityConstants.ROLE_CLAIM);
        return role == null ? List.of() : List.of(String.valueOf(role));
    }
}
