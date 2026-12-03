package com.railcab.reports.search;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * How the report service publishes what it stores to the platform's search service (Rider_SearchAPI): the stream the search
 * service reads and whether publishing is on. The Redis connection is the service's ordinary one ({@code spring.data.redis.*}),
 * which in a deployment points at the search service's Redis.
 */
@Component
@ConfigurationProperties(prefix = "reports.search")
public class ReportsSearchProperties {

    /** Name of the Redis stream Rider_SearchAPI consumes (its {@code railcab.search.stream.name}). */
    private String streamName = "railcab:search:index-stream";

    /** False stops publishing (nothing is sent to the search service); the records themselves are unaffected. */
    private boolean indexingEnabled = true;

    /**
     * Approximate cap on the stream's length (XADD MAXLEN ~), so it does not grow forever. Keep it well above any backlog
     * the search service may fall behind by: entries trimmed before they are read are lost to the index until a reindex.
     */
    private long streamMaxLength = ReportsSearchConstants.DEFAULT_STREAM_MAX_LENGTH;

    public String getStreamName() {
        return streamName;
    }

    public void setStreamName(String streamName) {
        this.streamName = streamName;
    }

    public long getStreamMaxLength() {
        return streamMaxLength;
    }

    public void setStreamMaxLength(long streamMaxLength) {
        this.streamMaxLength = streamMaxLength;
    }

    public boolean isIndexingEnabled() {
        return indexingEnabled;
    }

    public void setIndexingEnabled(boolean indexingEnabled) {
        this.indexingEnabled = indexingEnabled;
    }
}
