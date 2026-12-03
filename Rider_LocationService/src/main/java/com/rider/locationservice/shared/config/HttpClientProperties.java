package com.rider.locationservice.shared.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * Shared connect/read/write/response timeout budget for every outbound WebClient in this
 * service (maps/routing provider calls). Kept small and fail-fast — the maps provider sits
 * on the hot path of fare estimation and nearby-driver search (per HLD §23.1: retry/fallback
 * on maps-provider failure requires these calls not to hang indefinitely).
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
