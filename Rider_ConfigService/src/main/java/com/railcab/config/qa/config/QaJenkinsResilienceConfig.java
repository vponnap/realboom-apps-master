package com.railcab.config.qa.config;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

/**
 * Resilience for the Config to Jenkins call that starts a QA build: a call timeout from
 * {@code railcab.config.qa.jenkins.timeout}, a small bulkhead and a circuit breaker. The call is never retried (it is
 * {@code UNSAFE}: a timeout may already have queued the build).
 */
@Configuration
public class QaJenkinsResilienceConfig {

    private static final Duration MIN_TIMEOUT = Duration.ofMillis(200);

    @Bean
    public ResilientCaller qaJenkinsResilientCaller(QaJenkinsProperties properties) {
        Duration timeout = properties.timeout().compareTo(MIN_TIMEOUT) < 0 ? MIN_TIMEOUT : properties.timeout();
        ResilienceProfile profile = ResilienceProfile.defaults()
                .withCallTimeout(timeout)
                .withMaxConcurrentCalls(4)
                .withBreaker(10, 5, 50f, Duration.ofSeconds(30));
        return new ResilientCaller("qa-jenkins", profile);
    }
}
