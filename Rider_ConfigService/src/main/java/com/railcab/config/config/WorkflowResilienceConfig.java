package com.railcab.config.config;

import java.time.Duration;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

/**
 * Resilience for the Config -> Workflow change-request submit. The call timeout is
 * {@code railcab.config.workflow.timeout-ms}; the breaker keeps the previous settings (window 10, minimum 5 calls,
 * 50% failures, 20 s open). Submit is never retried (UNSAFE), so the retry settings are not used.
 */
@Configuration
public class WorkflowResilienceConfig {

    @Bean
    public ResilientCaller workflowResilientCaller(ConfigServiceProperties properties) {
        long timeoutMs = Math.max(properties.getWorkflow().getTimeoutMs(), 200);
        ResilienceProfile profile = ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofMillis(timeoutMs))
                .withMaxConcurrentCalls(10)
                .withBreaker(10, 5, 50f, Duration.ofSeconds(20));
        return new ResilientCaller("workflow-service", profile);
    }
}
