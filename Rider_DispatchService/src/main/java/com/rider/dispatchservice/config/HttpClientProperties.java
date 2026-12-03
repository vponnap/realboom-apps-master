package com.rider.dispatchservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Timeouts applied to every outbound WebClient this service builds (LocationServiceClient,
 * RideServiceClient) — these are synchronous, blocking calls on the hot dispatch path, so
 * a hung Location/Ride service must not hang this service's request threads indefinitely.
 */
@Data
@Component
@ConfigurationProperties(prefix = "rider.http-client")
public class HttpClientProperties {
    private int connectTimeoutMs = 3000;
    private int readTimeoutMs = 5000;
    private int writeTimeoutMs = 5000;
    private int responseTimeoutMs = 5000;
}
