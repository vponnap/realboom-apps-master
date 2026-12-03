package com.railcab.searchsync.domain.index;

/**
 * One action of a bulk request.
 *
 * @param type   what to do
 * @param id     the document id
 * @param source JSON source (null for DELETE)
 * @param bytes  the exact size this action adds to the bulk body
 */
public record BulkAction(Type type, String id, String source, int bytes) {

    /** The action kinds. */
    public enum Type {
        /** Replace the document. */
        INDEX,
        /** Partial update with upsert. */
        MERGE,
        /** Delete the document. */
        DELETE
    }
}
