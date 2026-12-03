package com.rider.locationservice.security;

import com.rider.locationservice.shared.LocationCommonConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.resilient.TenantIdPropagation;
import com.rider.locationservice.shared.dto.ResponseObject;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Service-to-service gate for {@code /api/v1/internal/**}: the header {@code X-Rider-Service-Token}
 * must equal {@code rider.internal.service-token} (constant-time compare). Used by Rider_RideService,
 * which resolves a route when a ride is created and holds no end-user token. A missing or wrong token
 * (or an unconfigured secret) is rejected with 401. Registered in {@link SecurityConfig}, not as a bean.
 */
@Slf4j
public class ServiceTokenAuthFilter extends OncePerRequestFilter {

    public static final String HEADER = LocationCommonConstants.SERVICE_TOKEN_HEADER;
    public static final String INTERNAL_PREFIX = SecurityConstants.INTERNAL_PATH_PREFIX;

    private final String secret;
    private final ObjectMapper objectMapper;

    public ServiceTokenAuthFilter(@Value("${rider.internal.service-token:}") String secret, ObjectMapper objectMapper) {
        this.secret = secret;
        this.objectMapper = objectMapper;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        String path = request.getRequestURI();
        return !(path.equals(INTERNAL_PREFIX) || path.startsWith(INTERNAL_PREFIX + "/"));
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String supplied = request.getHeader(HEADER);
        if (supplied == null || secret == null || secret.isBlank()
                || !MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
            log.warn("Rejected internal call {} {}: missing or invalid {}", request.getMethod(), request.getRequestURI(), HEADER);
            response.setStatus(HttpStatus.UNAUTHORIZED.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            objectMapper.writeValue(response.getWriter(), ResponseObject.builder()
                    .status(false).errorMsg(SecurityConstants.MSG_INVALID_SERVICE_TOKEN).build());
            return;
        }
        // The organization header is trusted only here, after the service token has been verified.
        String tenantId = request.getHeader(TenantConstants.TENANT_HEADER);
        tenantId = tenantId == null || tenantId.isBlank() ? null : tenantId.trim();
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                new AuthPrincipal(SecurityConstants.INTERNAL_SERVICE_USER_ID, TenantConstants.SERVICE_ROLE, tenantId), null,
                List.of(new SimpleGrantedAuthority(SecurityConstants.SERVICE_AUTHORITY))));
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
