package com.railcab.wallet.config.security;

import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;
import java.util.Locale;

import static com.railcab.wallet.config.security.SecurityConstants.*;

/**
 * Service-to-service authentication of the internal chain ({@code /api/v1/wallet/internal/**}). Accepts the shared
 * header {@code X-Rider-Service-Token} (compared in constant time) or a bearer JWT with role SERVICE. The caller is
 * recorded as {@code SERVICE:<name>} (name from {@code X-Rider-Service-Name}, or the service JWT's subject). The
 * organization the call acts for is the service JWT's {@code tenantId} claim, else the {@code X-Tenant-Id} header
 * (honoured only after the credential check), else the default tenant (except on the credit endpoints listed in {@link SecurityConstants#TENANT_REQUIRED_INTERNAL_PATHS},
 * where a missing organization is answered 400); a malformed header is answered 400. End-user
 * tokens are never accepted here. Not a Spring bean on purpose.
 */
public class ServiceAuthenticationFilter extends OncePerRequestFilter {

    private final byte[] secret;
    private final JwtService jwtService;
    private final String defaultTenant;

    public ServiceAuthenticationFilter(String secret, JwtService jwtService, String defaultTenant) {
        this.secret = secret == null || secret.isBlank() ? null : secret.getBytes(StandardCharsets.UTF_8);
        this.jwtService = jwtService;
        this.defaultTenant = defaultTenant;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        boolean authenticated = false;
        String name = null;
        String tokenTenant = null;
        if (matchesSharedToken(request.getHeader(SERVICE_TOKEN_HEADER))) {
            authenticated = true;
            name = request.getHeader(SERVICE_NAME_HEADER);
        } else {
            Claims claims = serviceJwt(request.getHeader(AUTHORIZATION_HEADER));
            if (claims != null) {
                authenticated = true;
                name = claims.getSubject();
                tokenTenant = TokenClaims.tenant(claims, null);
            }
        }
        if (authenticated) {
            // The header is read only here, after the credential check, so an end user can never choose an organization.
            // Credit endpoints never fall back to the default organization: a missing tenant is a 400, not a wrong wallet.
            String fallback = requiresExplicitTenant(request) ? null : defaultTenant;
            String header = request.getHeader(TENANT_HEADER);
            String tenant = ServiceTenantResolver.resolve(tokenTenant, header, fallback);
            if (tenant == null) {
                boolean named = (tokenTenant != null && !tokenTenant.isBlank()) || (header != null && !header.isBlank());
                refuse(response, named ? TENANT_INVALID_MESSAGE : TENANT_REQUIRED_MESSAGE, named ? TENANT_INVALID_CODE : TENANT_REQUIRED_CODE);
                return;
            }
            WalletPrincipal principal = new WalletPrincipal(SERVICE_PREFIX + clean(name), List.of(SERVICE_ROLE), null,
                    tenant, true);
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(principal,
                    null, List.of(new SimpleGrantedAuthority(ROLE_PREFIX + SERVICE_ROLE))));
        }
        chain.doFilter(request, response);
    }

    /** Answers 400 with the wallet's error envelope, so the caller sees which rule refused it. */
    private static void refuse(HttpServletResponse response, String message, String code) throws IOException {
        response.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        response.setContentType(JSON_CONTENT_TYPE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        response.getWriter().write(String.format(ERROR_BODY_TEMPLATE, message, code, java.time.Instant.now()));
    }

    private static boolean requiresExplicitTenant(HttpServletRequest request) {
        String path = request.getRequestURI();
        return path != null && (TENANT_REQUIRED_INTERNAL_PATHS.stream().anyMatch(path::equals)
                || TENANT_REQUIRED_INTERNAL_PREFIXES.stream().anyMatch(p -> path.equals(p) || path.startsWith(p + "/")));
    }

    private boolean matchesSharedToken(String supplied) {
        return supplied != null && secret != null
                && MessageDigest.isEqual(secret, supplied.getBytes(StandardCharsets.UTF_8));
    }

    private Claims serviceJwt(String authorization) {
        if (authorization == null || !authorization.startsWith(BEARER_PREFIX)) {
            return null;
        }
        try {
            Claims claims = jwtService.parse(authorization.substring(BEARER_PREFIX.length()));
            return TokenClaims.isService(claims) ? claims : null;
        } catch (JwtException | IllegalArgumentException e) {
            return null;
        }
    }

    private static String clean(String name) {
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
