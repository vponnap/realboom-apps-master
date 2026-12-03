package com.rider.pricingservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.pricingservice.dto.ResponseObject;
import com.railcab.resilient.TenantIdPropagation;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Minimal bearer-token gate — no Spring Security dependency, just signature+expiry
 * validation via {@link JwtService} (same secret/algorithm as the monolith's JwtService),
 * mirroring the monolith's security.JwtAuthenticationFilter pattern. This service never
 * issues tokens (no login endpoint) — it only trusts tokens signed by the shared secret.
 *
 * Public paths (health/actuator) bypass the check entirely; everything else under
 * /pricing/** requires a valid, non-expired bearer token.
 *
 * Path values here are matched against request.getServletPath(), which is NOT affected
 * by ApiVersionConfig's per-@RestController addPathPrefix (that only changes handler
 * mapping, not the servlet path) — so the /api/v1 prefix must be spelled out explicitly.
 * Actuator endpoints are not @RestController-annotated and so stay unprefixed.
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String[] PUBLIC_PATHS = {
            "/api/v1/pricing/health",
            "/actuator",
            // Swagger/OpenAPI docs (central Swagger UI via the gateway, no user JWT).
            "/v3/api-docs",
            "/swagger-ui",
            "/swagger-ui.html",
            // Javadoc (static, packaged into the jar).
            "/javadoc"
    };

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        // Service-to-service paths are authenticated by ServiceTokenAuthFilter instead.
        if (ServiceTokenAuthFilter.isInternalPath(request)) {
            return true;
        }
        for (String publicPath : PUBLIC_PATHS) {
            if (path.equals(publicPath) || path.startsWith(publicPath + "/")) {
                return true;
            }
        }
        return false;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(TenantConstants.AUTHORIZATION_HEADER);
        if (header == null || !header.startsWith(TenantConstants.BEARER_PREFIX)) {
            reject(response, "Authentication required. Please login.");
            return;
        }

        String token = header.substring(TenantConstants.BEARER_PREFIX.length()).trim();
        String tenantId = null;
        try {
            String userId = jwtService.extractUserId(token);
            String role = jwtService.extractRole(token);
            tenantId = jwtService.extractTenantId(token);
            request.setAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE, new AuthPrincipal(userId, role, tenantId));
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("JWT validation failed for {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
            reject(response, "Invalid or expired authentication token.");
            return;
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

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ResponseObject.builder()
                .status(false)
                .errorMsg(message)
                .build());
    }
}
