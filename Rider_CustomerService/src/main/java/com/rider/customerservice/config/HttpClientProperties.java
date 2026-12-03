package com.rider.customerservice.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Timeouts applied to this service's outbound WebClient (DmsServiceClient). Same property
 * names/defaults as Rider_DispatchService's rider.http-client.* — a hung DMS must not hang
 * this service's request threads indefinitely.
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
