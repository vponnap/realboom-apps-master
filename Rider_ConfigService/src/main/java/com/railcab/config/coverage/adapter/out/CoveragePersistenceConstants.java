package com.railcab.config.coverage.adapter.out;

/** Stored field names used in queries by the coverage-run JPA and Mongo adapters. */
public final class CoveragePersistenceConstants {

    private CoveragePersistenceConstants() {
    }

    public static final String FIELD_CREATED_AT = "createdAt";
    public static final String FIELD_RUN_ID = "runId";
    /** Mongo primary key field. */
    public static final String FIELD_MONGO_ID = "_id";
    /** The stored document body, left out of list queries. */
    public static final String FIELD_DOCUMENT = "document";
}
