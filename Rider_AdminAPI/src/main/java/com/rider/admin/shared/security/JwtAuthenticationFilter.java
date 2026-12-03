package com.rider.admin.shared.security;

import org.springframework.http.HttpHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import com.railcab.resilient.TenantIdPropagation;
import lombok.extern.slf4j.Slf4j;
import org.slf4j.MDC;
import org.springframework.lang.NonNull;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;

@Slf4j
@Component
@RequiredArgsConstructor
public class JwtAuthenticationFilter extends OncePerRequestFilter {

    private final JwtTokenService jwtTokenService;

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String token = jwtTokenService.extractTokenFromHeader(request.getHeader(HttpHeaders.AUTHORIZATION));
        String tenantId = null;

        if (token != null && jwtTokenService.isTokenValid(token)) {
            tenantId = jwtTokenService.extractTenantId(token);
            String userId = jwtTokenService.extractUserId(token);
            String role = jwtTokenService.extractRole(token);
            // A UAM user can hold several roles; grant all of them so hasAnyRole(...) checks
            // pass for any role the user has, not just the primary one.
            List<String> roles = jwtTokenService.extractRoles(token);
            List<SimpleGrantedAuthority> authorities = roles.stream()
                    .map(r -> new SimpleGrantedAuthority(SecurityConstants.ROLE_PREFIX + r))
                    .toList();

            AuthContext authContext = new AuthContext(userId, role, tenantId, roles, jwtTokenService.extractFullName(token));
            UsernamePasswordAuthenticationToken authentication =
                    new UsernamePasswordAuthenticationToken(authContext, null, authorities);

            SecurityContextHolder.getContext().setAuthentication(authentication);
            request.setAttribute("authContext", authContext);
        }

        // The verified token's organization rides along on every call this request makes to a sibling service
        // (TenantIdPropagation), so that service limits its answer to it.
        if (tenantId != null) {
            MDC.put(TenantIdPropagation.MDC_KEY, tenantId);
        }
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(TenantIdPropagation.MDC_KEY);
        }
    }
}
