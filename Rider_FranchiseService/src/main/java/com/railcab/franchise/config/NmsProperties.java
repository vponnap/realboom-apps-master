package com.railcab.franchise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import jakarta.validation.constraints.NotBlank;

/**
 * Where the notification service is, how its calls are protected and the bounded executor the mails are sent on
 * ({@code franchise.nms.*}).
 *
 * @param baseUrl        address of NMS; the default is the load-balanced service name
 * @param internalApiKey NMS's internal API key, sent only when set
 * @param resilience     timeouts, retries, bulkhead and circuit breaker of the calls
 * @param executor       size of the executor mails are sent on (never unbounded)
 */
@ConfigurationProperties(prefix = "franchise.nms")
public record NmsProperties(@DefaultValue("http://RealBoom-NMS") @NotBlank String baseUrl,
                            @DefaultValue("") String internalApiKey,
                            @DefaultValue ResilienceProperties resilience,
                            @DefaultValue Executor executor) {

    /** Threads and queue of the mail executor. */
    public record Executor(@DefaultValue("2") int coreSize, @DefaultValue("4") int maxSize, @DefaultValue("200") int queueCapacity) {
    }
}
