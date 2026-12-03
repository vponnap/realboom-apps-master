package com.railcab.train.reconciliation;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

/** Wires the reconciliation policy and decider from {@code railcab.train.reconciliation.*}. */
@Configuration
public class ReconciliationConfig {

    /**
     * Backoff schedule and attempt limit.
     *
     * @param baseSeconds  delay after the first attempt
     * @param maxSeconds   cap of the delay
     * @param maxAttempts  attempts before manual review
     */
    @Bean
    public ReconciliationPolicy reconciliationPolicy(
            @Value("${railcab.train.reconciliation.base-delay-seconds:300}") long baseSeconds,
            @Value("${railcab.train.reconciliation.max-delay-seconds:3600}") long maxSeconds,
            @Value("${railcab.train.reconciliation.max-attempts:20}") int maxAttempts) {
        return new ReconciliationPolicy(Duration.ofSeconds(baseSeconds), Duration.ofSeconds(maxSeconds), maxAttempts);
    }

    /**
     * The pure decision function.
     *
     * @param policy the schedule
     */
    @Bean
    public ReconciliationDecider reconciliationDecider(ReconciliationPolicy policy) {
        return new ReconciliationDecider(policy);
    }
}
