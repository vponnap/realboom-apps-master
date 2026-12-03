package com.rider.admin.shared.config;

import com.rider.admin.shared.security.RateLimitFilter;
import io.github.resilience4j.ratelimiter.RateLimiterConfig;
import io.github.resilience4j.ratelimiter.RateLimiterRegistry;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/**
 * Builds the "auth" and "api" resilience4j rate limiters from
 * {@link RateLimitProperties}, which was previously registered as
 * {@code @ConfigurationProperties} but never read anywhere.
 */
@Configuration
@RequiredArgsConstructor
public class RateLimiterBeansConfig {

    private final RateLimitProperties rateLimitProperties;

    /**
     * {@link RateLimitFilter} is a {@code @Component}, so Spring Boot would
     * otherwise auto-register it a second time as a plain servlet filter in
     * addition to the explicit {@code addFilterBefore} wiring into the
     * Spring Security chain in {@link SecurityConfig} — silently consuming
     * two permits per request. This disables that automatic registration so
     * the security chain is the only place it runs.
     */
    @Bean
    public FilterRegistrationBean<RateLimitFilter> disableRateLimitFilterAutoRegistration(RateLimitFilter filter) {
        FilterRegistrationBean<RateLimitFilter> registration = new FilterRegistrationBean<>(filter);
        registration.setEnabled(false);
        return registration;
    }

    @Bean
    public RateLimiterRegistry rateLimiterRegistry() {
        RateLimiterRegistry registry = RateLimiterRegistry.ofDefaults();
        // Named *configs*, not shared limiter instances — RateLimitFilter creates
        // one limiter per (bucket, client IP) from these so the limit applies
        // per-client, not globally across every caller sharing a bucket.
        registry.addConfiguration("auth", toConfig(rateLimitProperties.getAuth()));
        registry.addConfiguration("api", toConfig(rateLimitProperties.getApi()));
        return registry;
    }

    private RateLimiterConfig toConfig(RateLimitProperties.EndpointLimit limit) {
        return RateLimiterConfig.custom()
                .limitForPeriod(limit.getLimit())
                .limitRefreshPeriod(Duration.ofSeconds(limit.getWindowSeconds()))
                .timeoutDuration(Duration.ZERO)
                .build();
    }
}
