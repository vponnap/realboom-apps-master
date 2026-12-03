package com.rider.dispatchservice.security;

import com.railcab.resilient.TenantIdPropagation;
import com.rider.dispatchservice.shared.constants.HttpHeaderConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Private service-to-service credential; never supplied to browser or mobile clients.
 * Same contract as Rider_RideService's ServiceAuthenticationFilter: header
 * {@value #HEADER} must equal {@code rider.internal.service-token} (constant-time compare),
 * in which case the request is authenticated as {@code ROLE_SERVICE}.
 *
 * <p>Additionally, on {@value #INTERNAL_PATH_PREFIX}** paths an invalid/missing token clears any
 * authentication a previous filter (e.g. an end-user JWT) may have set, so ROLE_SERVICE on
 * internal endpoints can only ever come from the service token.
 */
public class ServiceAuthenticationFilter extends OncePerRequestFilter {

    public static final String HEADER = HttpHeaderConstants.SERVICE_TOKEN_HEADER;
    static final String INTERNAL_PATH_PREFIX = SecurityConstants.INTERNAL_PATH_PREFIX;

    /** The organization a backend service acts for, when acting for a user's session; honoured only with a valid service token. */
    public static final String TENANT_HEADER = HttpHeaderConstants.TENANT_HEADER;

    private final String secret;

    public ServiceAuthenticationFilter(String secret) {
        this.secret = secret;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String supplied = request.getHeader(HEADER);
        String tenantId = null;
        if (supplied != null && secret != null && !secret.isBlank()
                && MessageDigest.isEqual(secret.getBytes(StandardCharsets.UTF_8), supplied.getBytes(StandardCharsets.UTF_8))) {
            String forwarded = request.getHeader(TENANT_HEADER);
            tenantId = forwarded == null || forwarded.isBlank() ? null : forwarded.trim();
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    new AuthPrincipal(SecurityConstants.INTERNAL_SERVICE_USER_ID, AuthPrincipal.SERVICE_ROLE, tenantId), null,
                    List.of(new SimpleGrantedAuthority(SecurityConstants.SERVICE_AUTHORITY))));
        } else if (request.getRequestURI() != null && request.getRequestURI().startsWith(INTERNAL_PATH_PREFIX)) {
            SecurityContextHolder.clearContext();
        }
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
