package com.railcab.searchsync.domain.store;

/** Where a record was rejected. Stored as text and queryable history, so the values never change. */
public final class RejectionStage {

    /** Turning the source row into a document failed. */
    public static final String PROCESS = "PROCESS";
    /** The document or its id is too large to send. */
    public static final String WRITE = "WRITE";
    /** Elasticsearch refused the item. */
    public static final String BULK = "BULK";
    /** A reconcile deletion failed. */
    public static final String RECONCILE = "RECONCILE";

    private RejectionStage() {
    }
}
