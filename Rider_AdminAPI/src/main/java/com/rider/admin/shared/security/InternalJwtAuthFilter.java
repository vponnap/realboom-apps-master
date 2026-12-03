package com.rider.admin.shared.security;

import org.springframework.http.HttpHeaders;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.shared.dto.ResponseObject;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Second, independent inbound JWT gate — guards ONLY {@code /internal/**}, validating tokens
 * signed with the shared platform {@code jwt.secret} (the same secret
 * {@code WorkflowWebClientConfig} signs AdminAPI's own outbound calls with, and the same one
 * Rider_WorkflowService's {@code WorkflowCallbackListener} uses to sign its callback POSTs).
 * This is a SEPARATE trust domain from {@link JwtAuthenticationFilter}, which validates
 * AdminAPI's own local admin-login secret ({@code app.security.jwt-secret}) for every other
 * admin-facing endpoint — the two secrets are never interchangeable, so each filter only ever
 * validates its own path space, mirroring Rider_OnboardingService's
 * JwtAuthFilter (/api/v1/onboarding, /api/v1/internal) + AdminJwtAuthFilter (/api/v1/admin)
 * dual-chain split.
 *
 * Unlike {@link JwtAuthenticationFilter} (which only conditionally sets authentication and lets
 * Spring Security's {@code authorizeHttpRequests} do the actual gating), this filter hard-rejects
 * with 401 itself on a missing/invalid/expired token — {@code /internal/**} is marked permitAll
 * in {@code SecurityConfig} precisely because this filter is the real gate for that path space,
 * same self-contained-gate design as Rider_OnboardingService's JwtAuthFilter.
 */
@Component
@Slf4j
public class InternalJwtAuthFilter extends OncePerRequestFilter {

    // Includes /api explicitly: with context-path removed in favor of ApiVersionConfig,
    // getServletPath() now returns the full path, and InternalWorkflowCallbackController's own
    // mapping is hardcoded to "/api/internal/workflow-callback" (excluded from the /api/v1
    // auto-prefix) to preserve this exact path.

    private final SecretKey key;
    private final ObjectMapper objectMapper;

    public InternalJwtAuthFilter(@Value("${jwt.secret:}") String jwtSecret, ObjectMapper objectMapper) {
        this.key = Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !(path.equals(SecurityConstants.INTERNAL_PREFIX) || path.startsWith(SecurityConstants.INTERNAL_PREFIX + "/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(SecurityConstants.BEARER_PREFIX)) {
            reject(response, "Authentication required.");
            return;
        }

        String token = header.substring(SecurityConstants.BEARER_PREFIX.length()).trim();
        try {
            Claims claims = Jwts.parserBuilder()
                    .setSigningKey(key)
                    .build()
                    .parseClaimsJws(token)
                    .getBody();
            String subject = claims.getSubject();
            AuthContext authContext = new AuthContext(subject, "SERVICE");
            SecurityContextHolder.getContext().setAuthentication(
                    new UsernamePasswordAuthenticationToken(
                            authContext, null, List.of(new SimpleGrantedAuthority("ROLE_SERVICE"))));
            request.setAttribute("authContext", authContext);
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("Internal JWT validation failed for {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
            reject(response, "Invalid or expired authentication token.");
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
