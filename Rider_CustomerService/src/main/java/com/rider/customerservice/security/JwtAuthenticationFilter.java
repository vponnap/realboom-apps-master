package com.rider.customerservice.security;

import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.customerservice.shared.constants.HttpHeaderConstants;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtService jwtService;

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                    HttpServletResponse response,
                                    FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(HttpHeaderConstants.BEARER_PREFIX)) {
            chain.doFilter(request, response);
            return;
        }

        String token = header.substring(HttpHeaderConstants.BEARER_PREFIX.length()).trim();
        String tenantId = null;
        try {
            String userId = jwtService.extractUserId(token);
            String role = jwtService.extractRole(token);
            tenantId = jwtService.extractTenantId(token);

            if (userId != null && SecurityContextHolder.getContext().getAuthentication() == null) {
                AuthPrincipal principal = new AuthPrincipal(userId, role, tenantId);
                var auth = new UsernamePasswordAuthenticationToken(
                        principal, null,
                        List.of(new SimpleGrantedAuthority(SecurityConstants.ROLE_AUTHORITY_PREFIX + role))
                );
                SecurityContextHolder.getContext().setAuthentication(auth);
            }
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("JWT validation failed for {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
        }

        // The verified token's organization rides along on every call this request makes to a sibling service
        // (TenantIdPropagation), so that service limits its answer to it.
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
