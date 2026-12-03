package com.matrimonial.api.config;

import com.matrimonial.api.service.workflow.ServiceTokens;
import com.matrimonial.api.util.SecurityConstants;
import io.jsonwebtoken.Claims;
import io.jsonwebtoken.JwtException;
import io.jsonwebtoken.Jwts;
import io.jsonwebtoken.security.Keys;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.http.HttpHeaders;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import javax.crypto.SecretKey;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.List;

/**
 * Authenticates a caller that holds the shared service token. The token is compared in constant time, and a blank
 * configured secret authenticates nobody (fail closed). Deliberately not a {@code @Component}: it is created by
 * {@link InternalServiceSecurityConfig} and runs only inside the internal filter chain, never on public paths.
 */
public class InternalServiceAuthenticationFilter extends OncePerRequestFilter {

    private final byte[] secret;
    private final SecretKey jwtKey;

    public InternalServiceAuthenticationFilter(String secret) {
        this(secret, null);
    }

    /**
     * @param secret    the shared {@code X-Rider-Service-Token} value
     * @param jwtSecret signs the {@code Authorization: Bearer} service tokens Rider_WorkflowService sends; blank
     *                  means such tokens are never accepted
     */
    public InternalServiceAuthenticationFilter(String secret, String jwtSecret) {
        this.secret = secret == null || secret.isBlank() ? null : secret.getBytes(StandardCharsets.UTF_8);
        this.jwtKey = jwtSecret == null || jwtSecret.isBlank() ? null
                : Keys.hmacShaKeyFor(jwtSecret.getBytes(StandardCharsets.UTF_8));
    }

    @Override
    protected void doFilterInternal(@NonNull HttpServletRequest request, @NonNull HttpServletResponse response,
                                    @NonNull FilterChain chain) throws ServletException, IOException {
        String supplied = request.getHeader(InternalServiceConstants.SERVICE_TOKEN_HEADER);
        if ((secret != null && supplied != null
                && MessageDigest.isEqual(secret, supplied.getBytes(StandardCharsets.UTF_8)))
                || hasValidServiceJwt(request)) {
            SecurityContextHolder.getContext().setAuthentication(new UsernamePasswordAuthenticationToken(
                    InternalServiceConstants.SERVICE_PRINCIPAL, null,
                    List.of(new SimpleGrantedAuthority(InternalServiceConstants.SERVICE_AUTHORITY))));
        }
        chain.doFilter(request, response);
    }

    /** True when the request carries a Bearer JWT signed with the platform secret whose role claim is SERVICE. */
    private boolean hasValidServiceJwt(HttpServletRequest request) {
        String header = request.getHeader(HttpHeaders.AUTHORIZATION);
        if (jwtKey == null || header == null || !header.startsWith(SecurityConstants.BEARER_PREFIX)) {
            return false;
        }
        try {
            Claims claims = Jwts.parser().verifyWith(jwtKey).build().parseSignedClaims(header.substring(SecurityConstants.BEARER_PREFIX.length())).getPayload();
            return ServiceTokens.SERVICE_ROLE.equals(claims.get(ServiceTokens.ROLE_CLAIM, String.class));
        } catch (JwtException | IllegalArgumentException e) {
            return false;
        }
    }
}
