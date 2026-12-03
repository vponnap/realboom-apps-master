package com.railcab.reports.security;

import static com.railcab.reports.security.GatewaySecurityConstants.DEFAULT_SERVICE_NAME;
import static com.railcab.reports.security.GatewaySecurityConstants.INTERNAL_PATH_PREFIX;
import static com.railcab.reports.security.GatewaySecurityConstants.MAX_SERVICE_NAME_LENGTH;
import static com.railcab.reports.security.GatewaySecurityConstants.SERVICE_AUTHORITY;
import static com.railcab.reports.security.GatewaySecurityConstants.SERVICE_NAME_HEADER;
import static com.railcab.reports.security.GatewaySecurityConstants.SERVICE_NAME_STRIP;
import static com.railcab.reports.security.GatewaySecurityConstants.SERVICE_PRINCIPAL_PREFIX;
import static com.railcab.reports.security.GatewaySecurityConstants.SERVICE_ROLE;
import static com.railcab.reports.security.GatewaySecurityConstants.SERVICE_TOKEN_HEADER;
import static com.railcab.reports.security.GatewaySecurityConstants.UNAUTHORIZED_BODY;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Authenticates the service-to-service paths ({@code /api/v1/reports/internal/**}), and only those, with the platform's
 * shared service token: the {@code X-Rider-Service-Token} header compared in constant time with
 * {@code railcab.reports.internal.service-token} (the same approach as Rider_DMS's and Rider_WalletService's internal
 * paths). A valid token grants the {@link GatewaySecurityConstants#SERVICE_AUTHORITY} authority and nothing else; the
 * gateway identity headers are ignored on these paths, and {@link GatewayAuthFilter} skips them. A request to an
 * internal path without a valid token gets 401 here, whatever else it carries.
 *
 * <p>No organization is bound for the request: an internal endpoint takes the organization it reports on from its own
 * validated parameter and binds it per query.
 */
@Component
public class InternalServiceAuthFilter extends OncePerRequestFilter {

    private final byte[] serviceToken;

    public InternalServiceAuthFilter(InternalAuthProperties properties) {
        this.serviceToken = StringUtils.hasText(properties.serviceToken())
                ? properties.serviceToken().getBytes(StandardCharsets.UTF_8) : null;
    }

    /** True for a path this filter is responsible for (and {@link GatewayAuthFilter} must skip). */
    public static boolean isInternalPath(String servletPath) {
        return servletPath != null
                && (servletPath.equals(INTERNAL_PATH_PREFIX) || servletPath.startsWith(INTERNAL_PATH_PREFIX + "/"));
    }

    /**
     * True for a request to an internal path. Uses the servlet path plus the path info (the path inside the
     * application, unaffected by the gateway's X-Forwarded-Prefix), so it holds however the dispatcher is mapped.
     */
    public static boolean isInternalRequest(HttpServletRequest request) {
        String servletPath = request.getServletPath() == null ? "" : request.getServletPath();
        String pathInfo = request.getPathInfo() == null ? "" : request.getPathInfo();
        return isInternalPath(servletPath + pathInfo);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return !isInternalRequest(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        if (!matchesServiceToken(request.getHeader(SERVICE_TOKEN_HEADER))) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(UNAUTHORIZED_BODY);
            return;
        }
        ReportsPrincipal principal = new ReportsPrincipal(
                SERVICE_PRINCIPAL_PREFIX + serviceName(request.getHeader(SERVICE_NAME_HEADER)), SERVICE_ROLE,
                List.of(SERVICE_ROLE), null, false);
        SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal, null,
                List.of(new SimpleGrantedAuthority(SERVICE_AUTHORITY))));
        try {
            chain.doFilter(request, response);
        } finally {
            SecurityContextHolder.clearContext();
        }
    }

    private boolean matchesServiceToken(String supplied) {
        return serviceToken != null && supplied != null
                && MessageDigest.isEqual(serviceToken, supplied.getBytes(StandardCharsets.UTF_8));
    }

    private static String serviceName(String name) {
        if (name == null) {
            return DEFAULT_SERVICE_NAME;
        }
        String cleaned = name.replaceAll(SERVICE_NAME_STRIP, "").toLowerCase(Locale.ROOT);
        if (cleaned.isEmpty()) {
            return DEFAULT_SERVICE_NAME;
        }
        return cleaned.length() > MAX_SERVICE_NAME_LENGTH ? cleaned.substring(0, MAX_SERVICE_NAME_LENGTH) : cleaned;
    }
}
