package com.fooddelivery.customer.security;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fooddelivery.customer.common.ApiError;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.time.Duration;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.Map;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
public class RateLimitFilter extends OncePerRequestFilter {
  private static final Logger log = LoggerFactory.getLogger(RateLimitFilter.class);
  private static final Map<String, Integer> STRICT_LIMITS =
      Map.of(
          "/api/v1/auth/login", 10,
          "/api/v1/auth/register", 5,
          "/api/v1/auth/forgot-password", 5,
          "/api/v1/auth/otp/request", 5,
          "/api/v1/auth/otp/verify", 10);
  private final StringRedisTemplate redis;
  private final ObjectMapper json;

  public RateLimitFilter(StringRedisTemplate redis, ObjectMapper json) {
    this.redis = redis;
    this.json = json;
  }

  @Override
  protected void doFilterInternal(
      HttpServletRequest request, HttpServletResponse response, FilterChain chain)
      throws ServletException, IOException {
    int limit = STRICT_LIMITS.getOrDefault(request.getRequestURI(), 120);
    String minute = Instant.now().truncatedTo(ChronoUnit.MINUTES).toString();
    String client = request.getRemoteAddr() == null ? "unknown" : request.getRemoteAddr();
    String key = "rate-limit:" + client + ":" + request.getRequestURI() + ":" + minute;
    try {
      Long count = redis.opsForValue().increment(key);
      if (count != null && count == 1) redis.expire(key, Duration.ofMinutes(2));
      if (count != null && count > limit) {
        response.setStatus(429);
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        json.writeValue(
            response.getOutputStream(),
            ApiError.of("RATE_LIMIT_EXCEEDED", "Too many requests. Try again shortly."));
        return;
      }
    } catch (RuntimeException unavailable) {
      log.warn("Rate-limit store unavailable; allowing request");
    }
    chain.doFilter(request, response);
  }
}
