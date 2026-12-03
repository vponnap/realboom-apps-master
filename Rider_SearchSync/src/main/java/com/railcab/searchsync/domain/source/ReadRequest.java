package com.railcab.searchsync.domain.source;

import java.time.Instant;

/**
 * What a reader is asked to read.
 *
 * @param from            inclusive lower bound of updated-at, or null
 * @param to              exclusive upper bound of updated-at, or null
 * @param orderByUpdated  true: order by (updated-at, key) and skip rows without updated-at; false: order by key
 * @param tenant          restrict to rows whose tenant field equals this, or null
 * @param resumeAfter     continue strictly after this position, or null to start at the beginning
 * @param fetchSize       rows requested from the source per round trip
 */
public record ReadRequest(Instant from, Instant to, boolean orderByUpdated, String tenant, SourceCursor resumeAfter,
                          int fetchSize) {

    /** A plain key-ordered read of everything. */
    public static ReadRequest all(int fetchSize) {
        return new ReadRequest(null, null, false, null, null, fetchSize);
    }

    /** The same request continuing after a cursor. */
    public ReadRequest resumingAfter(SourceCursor cursor) {
        return new ReadRequest(from, to, orderByUpdated, tenant, cursor, fetchSize);
    }
}
