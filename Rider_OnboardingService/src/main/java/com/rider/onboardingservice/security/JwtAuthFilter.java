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
 * Minimal bearer-token gate validating tokens signed with the shared jwt.secret — mirrors
 * Rider_PricingService's JwtAuthFilter exactly. Scoped IN (rather than scoped-out via a
 * public-paths list) to /api/v1/internal/** only. /api/v1/onboarding/** is intentionally public
 * (no JWT required) — callers self-report identity via userId in the request body instead; see
 * OnboardingRuntimeController. AdminJwtAuthFilter is the independent chain guarding
 * /api/v1/onboarding/admin/** with a different secret — each filter only ever touches its own path space.
 *
 * /api/v1/internal/** is only ever called server-to-server by Rider_WorkflowService, which
 * mints its outbound token with claim role="SERVICE" (see Rider_WorkflowService's
 * WebClientConfig#mintServiceToken) signed with this same shared secret. This filter enforces
 * that claim for the internal prefix specifically -- previously it only checked the signature
 * and accepted ANY validly-signed token there, including an ordinary customer/driver's own JWT
 * (same shared secret), letting any authenticated caller forge a workflow-decision callback
 * (e.g. approve/reject someone else's onboarding submission) via
 * InternalWorkflowCallbackController.
 *
 * Path values are matched against request.getServletPath(), which is NOT affected by
 * ApiVersionConfig's per-@RestController addPathPrefix — so the /api/v1 prefix is spelled
 * out explicitly here.
 */
@Component
@Order(1)
@RequiredArgsConstructor
@Slf4j
public class JwtAuthFilter extends OncePerRequestFilter {

    private final JwtService jwtService;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getServletPath();
        return !matchesPrefix(path, SecurityConstants.INTERNAL_PATH_PREFIX);
    }

    private boolean matchesPrefix(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (header == null || !header.startsWith(OnboardingCommonConstants.BEARER_PREFIX)) {
            reject(response, SecurityConstants.MSG_AUTHENTICATION_REQUIRED);
            return;
        }

        String token = header.substring(OnboardingCommonConstants.BEARER_PREFIX.length()).trim();
        String userId;
        String role;
        try {
            userId = jwtService.extractUserId(token);
            role = jwtService.extractRole(token);
        } catch (JwtException | IllegalArgumentException e) {
            log.warn("JWT validation failed for {} {}: {}", request.getMethod(), request.getRequestURI(), e.getMessage());
            reject(response, SecurityConstants.MSG_INVALID_TOKEN);
            return;
        }

        if (matchesPrefix(request.getServletPath(), SecurityConstants.INTERNAL_PATH_PREFIX) && !TenantAccessConstants.SERVICE_ROLE.equals(role)) {
            log.warn("Rejected non-service caller on internal path {} {}: role={}",
                    request.getMethod(), request.getRequestURI(), role);
            reject(response, SecurityConstants.MSG_ACCESS_DENIED);
            return;
        }

        // The organization header is honoured only here, after the signature and SERVICE-role checks above.
        String tenantId = request.getHeader(TenantAccessConstants.TENANT_HEADER);
        request.setAttribute(TenantAccessConstants.AUTH_PRINCIPAL_ATTRIBUTE, new AuthPrincipal(userId, role,
                tenantId != null && !tenantId.isBlank() ? tenantId.trim() : null));
        chain.doFilter(request, response);
    }

    private void reject(HttpServletResponse response, String message) throws IOException {
        response.setStatus(HttpStatus.UNAUTHORIZED.value());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        objectMapper.writeValue(response.getWriter(), ResponseObject.error(message));
    }
}
