package com.railcab.config.qa.config;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

/**
 * Resilience for the Config to Audit call: a call timeout from {@code railcab.config.qa.audit.timeout}, a small bulkhead and a
 * circuit breaker. The call is {@code SAFE} (the audit service stores an event id once), so it may be retried.
 */
@Configuration
public class QaAuditResilienceConfig {

    private static final Duration MIN_TIMEOUT = Duration.ofMillis(200);

    @Bean
    public ResilientCaller qaAuditResilientCaller(QaAuditProperties properties) {
        Duration timeout = properties.timeout().compareTo(MIN_TIMEOUT) < 0 ? MIN_TIMEOUT : properties.timeout();
        ResilienceProfile profile = ResilienceProfile.defaults()
                .withCallTimeout(timeout)
                .withMaxConcurrentCalls(4)
                .withBreaker(10, 5, 50f, Duration.ofSeconds(30));
        return new ResilientCaller("qa-audit", profile);
    }
}
