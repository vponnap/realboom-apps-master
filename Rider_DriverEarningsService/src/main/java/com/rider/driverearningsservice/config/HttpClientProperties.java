package com.rider.driverearningsservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Timeouts applied to this service's outbound WebClients (RideServiceClient,
 * CustomerServiceClient, DispatchServiceClient) — a hung upstream service must not hang
 * this service's own request threads indefinitely. Same property names/defaults as
 * Rider_CustomerService/Rider_DispatchService's rider.http-client.*.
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
