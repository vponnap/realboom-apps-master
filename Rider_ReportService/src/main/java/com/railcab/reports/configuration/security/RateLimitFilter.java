package com.railcab.reports.configuration.security;

import com.railcab.reports.constants.ReportsConstants;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.util.AntPathMatcher;
import org.springframework.util.StringUtils;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.List;
import java.util.Locale;
import java.util.Objects;

import com.railcab.reports.util.security.SecurityContextUtil;

@Component
@Slf4j
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String RATE_LIMIT_PREFIX = "ratelimit";
    private static final String TOO_MANY_REQUESTS_BODY =
            "{\"error\":\"RATE_LIMIT_EXCEEDED\",\"message\":\"Too many requests\"}";

    private final RateLimitService rateLimitService;
    private final RateLimitingProperties rateLimitingProperties;
    private final AntPathMatcher pathMatcher = new AntPathMatcher();

    public RateLimitFilter(RateLimitService rateLimitService, RateLimitingProperties rateLimitingProperties) {
        this.rateLimitService = rateLimitService;
        this.rateLimitingProperties = rateLimitingProperties;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        return ReportsConstants.METHOD_OPTIONS.equalsIgnoreCase(request.getMethod()) || !rateLimitingProperties.isEnabled();
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain) throws ServletException, IOException {
        String path = normalizePath(request.getRequestURI());
        String method = request.getMethod();

        RateLimitingProperties.Policy policy = resolvePolicy(path, method);
        if (policy == null) {
            filterChain.doFilter(request, response);
            return;
        }

        String subjectKey = extractSubjectKey(request, policy.getKeyBy());
        String redisKey = buildKey(path, method, subjectKey, policy.getWindowSeconds());
        RateLimitService.RateLimitDecision decision =
                rateLimitService.evaluate(redisKey, policy.getLimit(), policy.getWindowSeconds());

        applyRateHeaders(response, decision);

        if (decision.allowed()) {
            filterChain.doFilter(request, response);
        } else {
            handleRateLimit(response, decision.retryAfterSeconds());
            log.warn("Rate limit exceeded: method={} path={} subject={} limit={} windowSeconds={}",
                    method, path, subjectKey, policy.getLimit(), policy.getWindowSeconds());
        }
    }

    private RateLimitingProperties.Policy resolvePolicy(String path, String method) {
        List<RateLimitingProperties.Policy> policies = rateLimitingProperties.getPolicies();
        if (policies == null || policies.isEmpty()) {
            return null;
        }
        for (RateLimitingProperties.Policy policy : policies) {
            if (policy == null || !StringUtils.hasText(policy.getPath())) {
                continue;
            }
            if (!pathMatcher.match(policy.getPath(), path)) {
                continue;
            }
            List<String> methods = policy.getMethods();
            if (methods == null || methods.isEmpty()) {
                return policy;
            }
            boolean methodMatch = methods.stream()
                    .filter(Objects::nonNull)
                    .anyMatch(m -> m.equalsIgnoreCase(method));
            if (methodMatch) {
                return policy;
            }
        }
        return null;
    }

    private String normalizePath(String uri) {
        if (!StringUtils.hasText(uri)) {
            return "/";
        }
        return uri.split("\\?")[0];
    }

    private String buildKey(String path, String method, String subject, int windowSeconds) {
        int safeWindowSeconds = Math.max(1, windowSeconds);
        long windowBucket = System.currentTimeMillis() / (safeWindowSeconds * 1000L);
        return RATE_LIMIT_PREFIX + ":" + method.toUpperCase(Locale.ROOT) + ":" + path + ":" + subject + ":" + windowBucket;
    }

    private String extractSubjectKey(HttpServletRequest request, RateLimitingProperties.KeyBy keyBy) {
        if (keyBy == RateLimitingProperties.KeyBy.IP) {
            return request.getRemoteAddr();
        }

        String principalName = SecurityContextUtil.currentPrincipalNameOrNull();
        if (StringUtils.hasText(principalName)) {
            return principalName;
        }

        String token = request.getHeader(ReportsConstants.HEADER_AUTHORIZATION);
        if (StringUtils.hasText(token)) {
            return "token-" + Integer.toHexString(token.hashCode());
        }
        return request.getRemoteAddr();
    }

    private void applyRateHeaders(HttpServletResponse response, RateLimitService.RateLimitDecision decision) {
        response.setHeader("X-RateLimit-Limit", String.valueOf(decision.limit()));
        response.setHeader("X-RateLimit-Remaining", String.valueOf(decision.remaining()));
        response.setHeader("X-RateLimit-Reset", String.valueOf(decision.retryAfterSeconds()));
    }

    private void handleRateLimit(HttpServletResponse response, long retryAfterSeconds) throws IOException {
        response.setStatus(429);
        response.setHeader("Retry-After", String.valueOf(retryAfterSeconds));
        response.setContentType("application/json");
        response.getWriter().write(TOO_MANY_REQUESTS_BODY);
    }
}
