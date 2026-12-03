package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where Rider_FranchiseService is, for the franchise-code lookup this API makes when a customer registers with a code. */
@Data
@ConfigurationProperties(prefix = "app.franchise-client")
public class FranchiseClientProperties {

    /**
     * Explicit base URL of Rider_FranchiseService, without the {@code /api/v1/franchise} path ({@code FRANCHISE_BASE_URL}).
     * Leave empty to find it by its Eureka name ({@link #discoveryUrl}); set it for a local run
     * (for example {@code http://localhost:9124}).
     */
    private String baseUrl = "";

    /** Address used when {@link #baseUrl} is empty: the service's Eureka id, resolved to a live instance. */
    private String discoveryUrl = "http://REALBOOM-FRANCHISESERVICE";

    /** Per-call timeout in milliseconds. */
    private long timeoutMs = 10000;
}
