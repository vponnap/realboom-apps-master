package com.matrimonial.api.config;

import lombok.Data;
import org.springframework.boot.context.properties.ConfigurationProperties;

/**
 * Limits on how fast one customer may browse, so profiles cannot be harvested in bulk. Counted per signed-in customer. The buckets
 * are in memory, so each instance enforces its own limit.
 */
@Data
@ConfigurationProperties(prefix = "app.browse-rate-limit")
public class BrowseRateLimitProperties {

    /** Master switch. */
    private boolean enabled = true;

    /** Profile pages opened per minute and per day. */
    private int profileViewsPerMinute = 40;
    private int profileViewsPerDay = 600;

    /** Searches per minute. */
    private int searchesPerMinute = 30;

    /** Photos fetched per minute (a profile page loads several). */
    private int photosPerMinute = 240;
}
