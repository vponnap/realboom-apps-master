package com.railcab.searchsync.domain.store;

/**
 * Reason codes written with a rejected record (next to its {@link RejectionStage}). Stored as text and queryable history,
 * so the values never change.
 */
public final class RejectionConstants {

    /** The source record has no key. */
    public static final String SOURCE_KEY_MISSING = "SOURCE_KEY_MISSING";
    /** The document id is above Elasticsearch's 512-byte limit. */
    public static final String ID_EXCEEDS_512_BYTES = "ID_EXCEEDS_512_BYTES";
    /** Prefix of a value that does not fit its slot; followed by the exception type and message. */
    public static final String INVALID_VALUE_PREFIX = "INVALID_VALUE: ";
    /** One document alone is larger than the bulk request byte limit. */
    public static final String DOCUMENT_EXCEEDS_BULK_BYTE_LIMIT = "DOCUMENT_EXCEEDS_BULK_BYTE_LIMIT";
    /** Prefix of an item Elasticsearch refused; followed by the HTTP status, error type and reason. */
    public static final String HTTP_STATUS_PREFIX = "HTTP_";

    private RejectionConstants() {
    }
}
