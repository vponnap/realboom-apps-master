package com.railcab.franchise.config;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.boot.context.properties.bind.DefaultValue;

import jakarta.validation.constraints.NotBlank;

/**
 * Where Rider_UAM is and how its calls are protected ({@code franchise.uam.*}).
 *
 * @param baseUrl    address of UAM; the default is the load-balanced service name
 * @param resilience timeouts, retries, bulkhead and circuit breaker of the calls
 */
@ConfigurationProperties(prefix = "franchise.uam")
public record UamProperties(@DefaultValue("http://RealBoom-UAM") @NotBlank String baseUrl,
                            @DefaultValue ResilienceProperties resilience) {
}
