package com.rider.rideservice.shared.idempotency;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;

/**
 * Registers {@link IdempotencyFilter} explicitly (rather than as an auto-detected
 * {@code @Component implements Filter} bean) so its URL pattern can be scoped precisely to the
 * ride endpoints that actually need request deduplication (create/assign-driver/payment-result,
 * and incidentally every other {@code /rides/**} POST — narrower scoping per-endpoint isn't
 * worth the complexity since the filter is a no-op unless the caller opts in with the header).
 */
@Configuration
@RequiredArgsConstructor
public class IdempotencyFilterConfig {

    private final StringRedisTemplate stringRedisTemplate;

    @Bean
    public FilterRegistrationBean<IdempotencyFilter> idempotencyFilterRegistration() {
        FilterRegistrationBean<IdempotencyFilter> registration =
                new FilterRegistrationBean<>(new IdempotencyFilter(stringRedisTemplate));
        registration.addUrlPatterns(IdempotencyConstants.URL_PATTERN);
        registration.setName(IdempotencyConstants.FILTER_NAME);
        return registration;
    }
}
