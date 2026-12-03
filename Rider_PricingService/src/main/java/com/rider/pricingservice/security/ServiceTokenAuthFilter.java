package com.rider.pricingservice.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.pricingservice.dto.ResponseObject;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

/**
 * Service-to-service gate for /api/v1/internal/** — mirrors Rider_RideService's
 * ServiceAuthenticationFilter: header X-Rider-Service-Token must equal
 * rider.internal.service-token (constant-time compare). A private credential, never given
 * to browser or mobile clients. JwtAuthFilter skips these paths, so this is their only check;
 * a missing/wrong token (or an unconfigured secret) is rejected with 401.
 */
@Component
@Order(1)
@Slf4j
public class ServiceTokenAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = TenantConstants.SERVICE_TOKEN_HEADER;
    public static final String INTERNAL_PREFIX = TenantConstants.INTERNAL_PATH_PREFIX;

    private final String secret;
    private final ObjectMapper objectMapper;

    public ServiceTokenAuthFilter(@Value("${rider.internal.service-token:}") String secret,
                                  ObjectMapper objectMapper) {
        this.secret = secret;
        this.objectMapper = objectMapper;
    }

    /**
     * Servlet path + path info (decoded and normalized by the container, so "/.." tricks
     * cannot move a request across the internal/public boundary); falls back to the request
     * URI minus context path when the container leaves both empty (e.g. MockMvc).
     */
    public static boolean isInternalPath(HttpServletRequest request) {
        String path = (request.getServletPath() == null ? "" : request.getServletPath())
                + (request.getPathInfo() == null ? "" : request.getPathInfo());
        if (path.isEmpty()) {
            String uri = request.getRequestURI();
            String contextPath = request.getContextPath();
            path = (contextPath != null && !contextPath.isEmpty() && uri.startsWith(contextPath))
                    ? uri.substring(contextPath.length()) : uri;
        }
        return path.equals(INTERNAL_PREFIX) || path.startsWith(INTERNAL_PREFIX + "/");
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isInternalPath(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request,
                                     HttpServletResponse response,
                                     FilterChain chain) throws ServletException, IOException {
        String supplied = request.getHeader(HEADER);
        if (supplied == null || secret == null || secret.isBlank()
                || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
            log.warn("Rejected internal call {} {}: missing or invalid {}", request.getMethod(), request.getRequestURI(), HEADER);
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), ResponseObject.builder()
                    .status(false)
                    .errorMsg("Invalid or missing service token.")
                    .build());
            return;
        }
        // The organization header is trusted only here, after the service token has been verified.
        String tenantId = request.getHeader(TenantConstants.TENANT_HEADER);
        tenantId = tenantId == null || tenantId.isBlank() ? null : tenantId.trim();
        request.setAttribute(TenantConstants.PRINCIPAL_ATTRIBUTE,
                new AuthPrincipal(TenantConstants.INTERNAL_SERVICE_USER_ID, TenantConstants.SERVICE_ROLE, tenantId));
        if (tenantId != null) {
            MDC.put(TenantIdPropagation.MDC_KEY, tenantId);
        }
        try {
            chain.doFilter(request, response);
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }
}
