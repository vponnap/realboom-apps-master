package com.rider.workflowservice.security;

import org.springframework.http.HttpHeaders;
import com.rider.workflowservice.common.CommonConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.workflowservice.dto.ResponseObject;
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
 * Minimal bearer-token gate — no Spring Security dependency, just signature+expiry validation
 * via {@link JwtService} (same secret/algorithm as every other Rider_* service), ported
 * verbatim from Rider_PricingService's security.JwtAuthFilter. This service never issues
 * tokens (no login endpoint) — it only trusts tokens signed by the shared secret. It is called
 * backend-to-backend only (no browser ever calls it directly), but it still validates the same
 * shared jwt.secret so only authenticated services can start/query/complete workflows.
 *
 * Public paths (health/actuator) bypass the check entirely; everything else under /workflow/**
 * requires a valid, non-expired bearer token.
 *
 * Path values here are matched against request.getServletPath(), which is NOT affected by
 * ApiVersionConfig's per-@RestController addPathPrefix (that only changes handler mapping, not
 * the servlet path) — so the /api/v1 prefix must be spelled out explicitly.
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private static final String[] PUBLIC_PATHS = {
            "/api/v1/workflow/health",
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
    private final GatewayElevation elevation;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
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
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(CommonConstants.BEARER_PREFIX)) {
            reject(response, "Authentication required. Please login.");
            return;
        }

        String token = header.substring(CommonConstants.BEARER_PREFIX.length()).trim();
        try {
            String userId = jwtService.extractUserId(token);
            String role = jwtService.extractRole(token);
            AuthPrincipal principal = new AuthPrincipal(userId, role, jwtService.extractRoles(token), jwtService.extractUsername(token),
                    elevation.isElevated(request), jwtService.extractTenantId(token));
            principal = withServiceTenant(principal, request.getHeader(TenantAccessConstants.TENANT_HEADER));
            if (isInternalPath(request.getServletPath()) && !principal.isService()) {
                log.warn("Rejected non-service caller on internal path {} {}", request.getMethod(), request.getRequestURI());
                reject(response, HttpStatus.FORBIDDEN, InternalAccessConstants.MSG_SERVICE_ONLY);
                return;
            }
            if (principal.isEndUser()) {
                reject(response, HttpStatus.FORBIDDEN, "Workflow is available to staff accounts only.");
                return;
            }
            request.setAttribute(TenantAccessConstants.PRINCIPAL_ATTRIBUTE, principal);
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("JWT validation failed for {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
            reject(response, "Invalid or expired authentication token.");
            return;
        }

        chain.doFilter(request, response);
    }

    private static boolean isInternalPath(String path) {
        return path.equals(InternalAccessConstants.INTERNAL_PATH_PREFIX)
                || path.startsWith(InternalAccessConstants.INTERNAL_PATH_PREFIX + "/");
    }

    /**
     * A verified service token may act inside one organization by sending {@code X-Tenant-Id}. The header counts only
     * for a {@code SERVICE} token that has no organization of its own; for a person it is ignored.
     */
    static AuthPrincipal withServiceTenant(AuthPrincipal principal, String headerValue) {
        boolean hasOwn = principal.tenantId() != null && !principal.tenantId().isBlank();
        if (!principal.isService() || hasOwn || headerValue == null || headerValue.isBlank()) {
            return principal;
        }
        return new AuthPrincipal(principal.userId(), principal.role(), principal.roles(), principal.username(),
                principal.elevated(), headerValue.trim());
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        reject(response, HttpStatus.UNAUTHORIZED, message);
    }

    private void reject(HttpServletResponse response, HttpStatus status, String message) throws IOException {
        response.setStatus(status.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ResponseObject.builder()
                .status(false)
                .errorMsg(message)
                .build());
    }
}
