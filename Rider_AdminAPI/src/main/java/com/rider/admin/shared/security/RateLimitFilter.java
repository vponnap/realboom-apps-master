package com.rider.admin.shared.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.admin.shared.config.RateLimitProperties;
import com.rider.admin.shared.dto.ResponseObject;
import io.github.resilience4j.ratelimiter.RateLimiter;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.lang.NonNull;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;

/**
 * Enforces {@link RateLimitProperties}: per-client-IP request limits on the
 * "auth" bucket (/v1/auth/**) and the "api" bucket (everything else under
 * /v1/**), using resilience4j's in-memory RateLimiter (already a transitive
 * dependency here, so no new library or Redis dependency is introduced).
 * Runs before {@link JwtAuthenticationFilter} so rejected requests never
 * reach auth/business logic.
 */
@Slf4j
@Component
@RequiredArgsConstructor
public class RateLimitFilter extends OncePerRequestFilter {

    private final RateLimitProperties rateLimitProperties;
    private final RateLimiterRegistry rateLimiterRegistry;
    private final ObjectMapper objectMapper;

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        // getRequestURI() always includes the servlet context-path (unlike getServletPath()).
        // Now that AdminAPI versions via ApiVersionConfig instead of context-path=/api, the full
        // path is "/api/v1/...", so this must match that -- not the old context-relative "/v1/".
        return !rateLimitProperties.isEnabled() || !request.getRequestURI().startsWith("/api/v1/");
    }

    @Override
    protected void doFilterInternal(
            @NonNull HttpServletRequest request,
            @NonNull HttpServletResponse response,
            @NonNull FilterChain filterChain) throws ServletException, IOException {

        String bucketName = request.getRequestURI().startsWith("/api/v1/auth/") ? "auth" : "api";
        String clientKey = clientKey(request);
        RateLimiter rateLimiter = rateLimiterRegistry.rateLimiter(bucketName + ":" + clientKey, bucketName);

        if (!rateLimiter.acquirePermission()) {
            log.warn("Rate limit exceeded for {} on bucket '{}'", clientKey, bucketName);
            response.setStatus(HttpStatus.TOO_MANY_REQUESTS.value());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.getWriter().write(objectMapper.writeValueAsString(
                    ResponseObject.error("Too many requests. Please try again later.", "RATE_LIMITED")));
            return;
        }

        filterChain.doFilter(request, response);
    }

    private String clientKey(HttpServletRequest request) {
        String forwardedFor = request.getHeader(SecurityConstants.FORWARDED_FOR_HEADER);
        return forwardedFor != null ? forwardedFor.split(",")[0].trim() : request.getRemoteAddr();
    }
}
