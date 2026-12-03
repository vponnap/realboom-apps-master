package com.railcab.reports.security;

import org.springframework.http.HttpMethod;
import static com.railcab.reports.security.GatewaySecurityConstants.ACTUATOR_PATH_PREFIX;
import static com.railcab.reports.security.GatewaySecurityConstants.GATEWAY_TOKEN_HEADER;
import static com.railcab.reports.security.GatewaySecurityConstants.ROLE_LIST_DELIMITER;
import static com.railcab.reports.security.GatewaySecurityConstants.TENANT_ID_HEADER;
import static com.railcab.reports.security.GatewaySecurityConstants.UNAUTHORIZED_BODY;
import static com.railcab.reports.security.GatewaySecurityConstants.USER_ELEVATED_HEADER;
import static com.railcab.reports.security.GatewaySecurityConstants.USER_ID_HEADER;
import static com.railcab.reports.security.GatewaySecurityConstants.USER_ROLES_HEADER;
import static com.railcab.reports.security.GatewaySecurityConstants.USER_ROLE_HEADER;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.List;

import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import com.railcab.reports.tenant.TenantContext;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

/**
 * Trusts the identity the API gateway forwards, and only after the shared secret checks out.
 *
 * <p>The platform authenticates at the gateway (JWT) and enforces the privilege catalogue per path and method. This filter
 * is the service side of that contract: a request is accepted only when {@code X-Gateway-Token} equals the configured
 * forward key (constant-time comparison) <em>and</em> {@code X-User-Id} is present. The user, roles, elevated flag and
 * organization are then published as a {@link ReportsPrincipal} in the Spring {@code SecurityContext}, and the
 * organization is bound to {@link TenantContext} for the persistence adapters. Nothing is read from the request body or
 * from an {@code Authorization} header: this service no longer parses tokens.
 *
 * <p>Monitoring probes (actuator) and the OpenAPI documents carry no gateway identity and are skipped here; the security
 * chain permits only those paths without authentication.
 */
@Component
public class GatewayAuthFilter extends OncePerRequestFilter {

    private final byte[] forwardKey;

    public GatewayAuthFilter(ReportsSecurityProperties properties) {
        this.forwardKey = properties.gatewayForwardKey().getBytes(StandardCharsets.UTF_8);
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // Servlet path: unaffected by the gateway's X-Forwarded-Prefix (forward-headers-strategy=framework).
        String path = request.getServletPath();
        // Internal (service-to-service) paths are authenticated by InternalServiceAuthFilter with the service token.
        return path.startsWith(ACTUATOR_PATH_PREFIX)
                || InternalServiceAuthFilter.isInternalRequest(request)
                || path.startsWith("/v3/api-docs")
                || path.startsWith("/swagger-ui")
                || isPreflight(request);
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        String token = request.getHeader(GATEWAY_TOKEN_HEADER);
        String userId = request.getHeader(USER_ID_HEADER);
        if (!matchesForwardKey(token) || !StringUtils.hasText(userId)) {
            response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
            response.setHeader(HttpHeaders.CONTENT_TYPE, MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(UNAUTHORIZED_BODY);
            return;
        }
        ReportsPrincipal principal = toPrincipal(request, userId.trim());
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(principal, null, List.of()));
        TenantContext.set(principal.tenantId());
        try {
            chain.doFilter(request, response);
        } finally {
            TenantContext.clear();
            SecurityContextHolder.clearContext();
        }
    }

    private ReportsPrincipal toPrincipal(HttpServletRequest request, String userId) {
        String tenantId = request.getHeader(TENANT_ID_HEADER);
        return new ReportsPrincipal(
                userId,
                request.getHeader(USER_ROLE_HEADER),
                parseRoles(request.getHeader(USER_ROLES_HEADER), request.getHeader(USER_ROLE_HEADER)),
                StringUtils.hasText(tenantId) ? tenantId.trim() : null,
                Boolean.parseBoolean(request.getHeader(USER_ELEVATED_HEADER)));
    }

    private static List<String> parseRoles(String rolesHeader, String singleRole) {
        if (StringUtils.hasText(rolesHeader)) {
            return Arrays.stream(rolesHeader.split(ROLE_LIST_DELIMITER))
                    .map(String::trim)
                    .filter(role -> !role.isEmpty())
                    .toList();
        }
        return StringUtils.hasText(singleRole) ? List.of(singleRole.trim()) : List.of();
    }

    private boolean matchesForwardKey(String supplied) {
        return supplied != null && MessageDigest.isEqual(forwardKey, supplied.getBytes(StandardCharsets.UTF_8));
    }

    /** CORS preflight requests never carry the gateway identity; the security chain's CORS handling answers them. */
    private static boolean isPreflight(HttpServletRequest request) {
        return HttpMethod.OPTIONS.name().equalsIgnoreCase(request.getMethod())
                && request.getHeader(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD) != null;
    }
}
