package com.rider.onboardingservice.security;

import org.springframework.http.HttpHeaders;
import com.rider.onboardingservice.common.OnboardingCommonConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.onboardingservice.dto.ResponseObject;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Independent filter chain guarding /api/v1/onboarding/admin/**, validating tokens signed with
 * app.security.jwt-secret — the SAME property name/value Rider_AdminAPI uses for its own
 * admin login tokens, so AdminWeb's existing admin session (already issued by AdminAPI)
 * works here with zero new login. Kept entirely separate from {@link JwtAuthFilter} (which
 * guards /api/v1/internal/** with the platform's other shared
 * jwt.secret) — confirmed design, not merged.
 *
 * Attaches an {@link AuthPrincipal} under the "adminPrincipal" request attribute (distinct
 * from JwtAuthFilter's "authPrincipal") so controllers can read the calling admin's userId
 * for audit fields (e.g. "who published this schema version").
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class AdminJwtAuthFilter extends OncePerRequestFilter {

    private final AdminJwtTokenService adminJwtTokenService;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !(path.equals(SecurityConstants.ADMIN_PATH_PREFIX) || path.startsWith(SecurityConstants.ADMIN_PATH_PREFIX + "/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(OnboardingCommonConstants.BEARER_PREFIX)) {
            reject(response, SecurityConstants.MSG_ADMIN_AUTHENTICATION_REQUIRED);
            return;
        }

        String token = header.substring(OnboardingCommonConstants.BEARER_PREFIX.length()).trim();
        try {
            if (!adminJwtTokenService.isTokenValid(token)) {
                reject(response, SecurityConstants.MSG_INVALID_ADMIN_TOKEN);
                return;
            }
            String userId = adminJwtTokenService.extractUserId(token);
            String role = adminJwtTokenService.extractRole(token);
            request.setAttribute(TenantAccessConstants.ADMIN_PRINCIPAL_ATTRIBUTE,
                    new AuthPrincipal(userId, role, adminJwtTokenService.extractTenantId(token)));
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Admin JWT validation failed for {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
            reject(response, SecurityConstants.MSG_INVALID_ADMIN_TOKEN);
            return;
        }

        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ResponseObject.error(message));
    }
}
