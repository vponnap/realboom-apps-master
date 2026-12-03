package com.railcab.searchsync.domain.source;

import java.time.Instant;

/**
 * The position of the last record a reader returned: its key and, for updated-at ordered reads, its updated-at. A
 * restarted reader continues strictly after it.
 *
 * @param updatedAt updated-at of the last record (null for key-ordered reads)
 * @param key       key of the last record in the source's native type
 */
public record SourceCursor(Instant updatedAt, Object key) {
}
