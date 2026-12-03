package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Member search runs on Rider_SearchAPI: this app publishes each profile to the shared index (through the Redis stream
 * that service listens on) and queries it over HTTP.
 */
@Data
@ConfigurationProperties(prefix = "app.search")
public class SearchProperties {

    /** Base URL of Rider_SearchAPI, without the {@code /api/v1/search} path. */
    private String baseUrl = "http://localhost:9116";

    /** Shared secret Rider_SearchAPI expects in {@code X-Gateway-Token} (its {@code GATEWAY_FORWARD_KEY}). */
    private String gatewayToken;

    /** Per-call timeout in milliseconds. */
    private long timeoutMs = 5000;

    /** The Redis stream Rider_SearchAPI consumes index and delete events from. */
    private String streamName = "railcab:search:index-stream";

    /** Publish profile changes to the index. Turn off only where there is no Redis (local tests). */
    private boolean indexingEnabled = true;

    /** Publish every existing profile once at startup, to fill an empty index. */
    private boolean reindexOnStart = false;
}
