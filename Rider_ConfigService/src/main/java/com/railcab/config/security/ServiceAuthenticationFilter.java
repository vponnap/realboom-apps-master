package com.railcab.config.security;

import org.springframework.http.HttpHeaders;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import com.railcab.resilient.TenantIdPropagation;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Service-to-service authentication for the internal chain. Two credentials are accepted, both of which grant
 * only ROLE_SERVICE and only on {@code /api/v1/config/internal/**}:
 * <ul>
 * <li>the shared header {@code X-Rider-Service-Token} compared with {@code rider.internal.service-token}
 * (same scheme as Rider_PaymentService / Rider_RideService), used by services that read settings;</li>
 * <li>a bearer JWT signed with the shared secret whose role is SERVICE, which is what Rider_WorkflowService
 * sends when it calls the apply callback.</li>
 * </ul>
 * Not a Spring bean on purpose (it would otherwise be registered on every chain).
 */
public class ServiceAuthenticationFilter extends OncePerRequestFilter {

    private final String secret;
    private final JwtService jwtService;

    public ServiceAuthenticationFilter(String secret, JwtService jwtService) {
        this.secret = secret;
        this.jwtService = jwtService;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (matchesSharedToken(request.getHeader(TenantConstants.SERVICE_TOKEN_HEADER))
                || hasServiceJwt(request.getHeader(HttpHeaders.AUTHORIZATION))) {
            // The organization header is trusted only here, after a service credential was verified.
            String tenantId = request.getHeader(TenantConstants.TENANT_HEADER);
            tenantId = tenantId == null || tenantId.isBlank() ? null : tenantId.trim();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    new AuthPrincipal(TenantConstants.SERVICE_NAME, tenantId, true), null, List.of()));
            if (tenantId != null) {
                MDC.put(TenantIdPropagation.MDC_KEY, tenantId);
            }
        }
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }

    private boolean matchesSharedToken(String supplied) {
        return supplied != null && secret != null && !secret.isBlank()
                && MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8));
    }

    private boolean hasServiceJwt(String authorization) {
        if (authorization == null || !authorization.startsWith(TenantConstants.BEARER_PREFIX)) {
            return false;
        }
        try {
            Claims claims = jwtService.parse(authorization.substring(TenantConstants.BEARER_PREFIX.length()));
            return TokenRoles.isService(claims);
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
