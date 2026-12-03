package com.railcab.train.config;

import java.time.Duration;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.railcab.resilient.ResilienceProfile;
import com.railcab.resilient.ResilientCaller;

/**
 * Resilience for Train -> NMS notification calls ({@code railcab.train.nms.resilience.*}). Notifications are
 * sent from booking/cancellation/refund code paths, so the call is short and bounded: a call timeout, a
 * bulkhead so a slow NMS cannot tie up unbounded threads, and a breaker so a dead NMS fails instantly.
 * Sends are UNSAFE (each carries a fresh message id), so they are never retried.
 */
@Configuration
public class NmsResilienceConfig {

    @Bean
    public ResilientCaller nmsResilientCaller(
            @Value("${railcab.train.nms.resilience.call-timeout-ms:5000}") long callTimeoutMs,
            @Value("${railcab.train.nms.resilience.max-concurrent-calls:10}") int maxConcurrentCalls,
            @Value("${railcab.train.nms.resilience.breaker-window-size:20}") int windowSize,
            @Value("${railcab.train.nms.resilience.breaker-minimum-calls:10}") int minimumCalls,
            @Value("${railcab.train.nms.resilience.breaker-failure-rate-percent:50}") float failureRatePercent,
            @Value("${railcab.train.nms.resilience.breaker-open-ms:30000}") long breakerOpenMs) {
        ResilienceProfile profile = ResilienceProfile.defaults()
                .withCallTimeout(Duration.ofMillis(callTimeoutMs))
                .withMaxConcurrentCalls(maxConcurrentCalls)
                .withBreaker(windowSize, minimumCalls, failureRatePercent, Duration.ofMillis(breakerOpenMs));
        return new ResilientCaller("nms-service", profile);
    }
}
