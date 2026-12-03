package com.railcab.searchsync.domain.job;

import java.time.Duration;

/** Fixed values of the sync domain: limits, defaults and the id scheme shared with Rider_SearchAPI. */
public final class SyncConstants {

    /** Separator between the lower-cased model and the key in a document id ({@code user:<key>}); SearchAPI's scheme. */
    public static final String ID_SEPARATOR = ":";
    /** Elasticsearch rejects an {@code _id} above this many UTF-8 bytes. */
    public static final int MAX_ID_BYTES = 512;

    public static final int MIN_CHUNK_SIZE = 1;
    public static final int MAX_CHUNK_SIZE = 5000;
    public static final int DEFAULT_CHUNK_SIZE = 1000;
    public static final int MIN_FETCH_SIZE = 1;
    public static final int MAX_FETCH_SIZE = 5000;
    public static final int DEFAULT_FETCH_SIZE = 1000;
    public static final int MIN_BULK_BYTES = 1024;
    public static final int MAX_BULK_BYTES = 20 * 1024 * 1024;
    public static final int DEFAULT_BULK_BYTES = 5 * 1024 * 1024;
    public static final int MAX_RETRY_LIMIT = 8;
    public static final int DEFAULT_RETRY_LIMIT = 3;
    public static final int MAX_SKIP_LIMIT = 1000;
    public static final int DEFAULT_SKIP_LIMIT = 10;
    public static final Duration MIN_BACKOFF = Duration.ofMillis(50);
    public static final Duration MAX_BACKOFF = Duration.ofSeconds(60);
    public static final Duration DEFAULT_BACKOFF_INITIAL = Duration.ofMillis(250);
    public static final Duration DEFAULT_BACKOFF_MAX = Duration.ofSeconds(5);
    public static final double DEFAULT_COUNT_TOLERANCE = 0.0;

    public static final Duration DEFAULT_OVERLAP = Duration.ofMinutes(10);
    public static final Duration MAX_OVERLAP = Duration.ofDays(7);
    public static final Duration MIN_DATE_RANGE_SPAN = Duration.ofMinutes(1);
    public static final Duration MAX_DATE_RANGE_SPAN = Duration.ofDays(92);
    public static final Duration DEFAULT_DATE_RANGE_SPAN = Duration.ofDays(31);

    public static final int MAX_RECONCILE_DELETIONS = 1_000_000;
    public static final int DEFAULT_RECONCILE_DELETIONS = 1000;
    public static final double DEFAULT_RECONCILE_RATIO = 0.10;
    /** Ids per source existence lookup and per index scan page during a reconcile. */
    public static final int RECONCILE_PAGE_SIZE = 500;
    /** The deletion-ratio rule only applies above this many stale documents; below it the absolute limit governs. */
    public static final int RECONCILE_RATIO_FLOOR = 10;

    public static final int MAX_PARITY_SAMPLE = 5000;
    public static final int DEFAULT_PARITY_SAMPLE = 200;
    public static final int PARITY_REPORTED_DIFFERENCES = 10;

    public static final int DEFAULT_REJECTED_RETENTION_DAYS = 30;
    public static final int MAX_REASON_LENGTH = 500;

    // Job-definition field paths, named in validation errors so the author can find the offending setting.
    public static final String FIELD_SOURCE_QUERY = "source.query";
    public static final String FIELD_SOURCE_ENTITY = "source.entity";
    public static final String FIELD_SOURCE_ARCHIVE_ENTITY = "source.archive.entity";
    public static final String FIELD_SOURCE_COLUMNS = "source.columns";
    public static final String FIELD_SOURCE_KEY = "source.key";
    public static final String FIELD_SOURCE_TENANT = "source.tenant";
    public static final String FIELD_SOURCE_UPDATED_AT = "source.updated-at";
    public static final String FIELD_SOURCE_WHERE = "source.where";

    private SyncConstants() {
    }
}
