package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/** Where Rider_UAM is, for the calls this API makes to it (creating a customer's account on an agent's behalf). */
@Data
@ConfigurationProperties(prefix = "app.uam-client")
public class UamClientProperties {

    /**
     * Explicit base URL of Rider_UAM, without the {@code /api/v1/uam} path ({@code UAM_BASE_URL}). Leave empty to find UAM by
     * its Eureka name ({@link #discoveryUrl}), which is what a deployment should do; set it for a local run
     * (for example {@code http://localhost:9103}).
     */
    private String baseUrl = "";

    /** Address used when {@link #baseUrl} is empty: UAM's Eureka service id, resolved to a live instance. */
    private String discoveryUrl = "http://REALBOOM-UAM";

    /** Per-call timeout in milliseconds. */
    private long timeoutMs = 10000;
}
