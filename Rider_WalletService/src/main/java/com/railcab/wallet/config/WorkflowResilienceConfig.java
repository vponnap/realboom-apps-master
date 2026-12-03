package com.railcab.wallet.config;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/** Timeout, bulkhead and breaker of the calls to other services (approval service, notification service). */
@Configuration
public class WorkflowResilienceConfig {

    @Bean
    public ResilientCaller workflowResilientCaller(@Value("${railcab.wallet.workflow.timeout-ms:3000}") long timeoutMs) {
        ResilienceProfile profile = ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofMillis(Math.max(timeoutMs, 200)))
                .withMaxConcurrentCalls(10)
                .withBreaker(10, 5, 50f, Duration.ofSeconds(20));
        return new ResilientCaller("workflow-service", profile);
    }

    /** Timeout, bulkhead and breaker of the calls to the notification service (Rider_NMS). */
    @Bean
    public ResilientCaller nmsResilientCaller(@Value("${railcab.wallet.nms.timeout-ms:3000}") long timeoutMs) {
        ResilienceProfile profile = ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofMillis(Math.max(timeoutMs, 200)))
                .withMaxConcurrentCalls(10)
                .withBreaker(10, 5, 50f, Duration.ofSeconds(20));
        return new ResilientCaller("nms", profile);
    }
}
