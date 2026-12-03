package com.railcab.train.admin.uam;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Settings of the UAM-backed user directory ({@code railcab.train.uam.*}).
 *
 * @param enabled          false keeps the no-op directory (admin rows then show only the contact details stored on
 *                         the booking)
 * @param url              UAM base URL (scheme and host, for example {@code http://uam:8080}); blank disables lookups
 *                         with a startup warning instead of calling a guessed address
 * @param callTimeout      time limit of one UAM call
 * @param connectTimeout   TCP connect timeout
 * @param cacheTtl         how long a looked-up user (or a confirmed miss) is remembered
 * @param cacheMaxEntries  most users kept in memory
 * @param batchSize        ids per UAM request (UAM accepts at most 100)
 * @param maxLookupsPerCall most uncached ids resolved for one list or export; the rest are shown without a name
 */
@ConfigurationProperties(prefix = "railcab.train.uam")
public record UamDirectoryProperties(Boolean enabled, String url, Duration callTimeout, Duration connectTimeout,
                                     Duration cacheTtl, Integer cacheMaxEntries, Integer batchSize,
                                     Integer maxLookupsPerCall) {

    /** Applies the defaults for settings that were not supplied. */
    public UamDirectoryProperties {
        enabled = enabled == null || enabled;
        url = url == null ? "" : url.trim();
        callTimeout = callTimeout == null ? Duration.ofSeconds(5) : callTimeout;
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
        cacheTtl = cacheTtl == null ? Duration.ofSeconds(60) : cacheTtl;
        cacheMaxEntries = cacheMaxEntries == null || cacheMaxEntries < 1 ? 5_000 : cacheMaxEntries;
        batchSize = batchSize == null || batchSize < 1 ? 100 : Math.min(batchSize, 100);
        maxLookupsPerCall = maxLookupsPerCall == null || maxLookupsPerCall < 1 ? 1_000 : maxLookupsPerCall;
    }
}
