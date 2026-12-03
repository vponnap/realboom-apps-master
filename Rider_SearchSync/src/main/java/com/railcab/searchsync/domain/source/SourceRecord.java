package com.railcab.searchsync.domain.source;

import java.time.Instant;
import java.util.Map;

/**
 * One row/document read from a source, in a neutral shape.
 *
 * @param key       the key in the source's native type
 * @param updatedAt the row's updated-at instant, or null when it has none
 * @param values    field/column name to value; nested documents are nested maps
 */
public record SourceRecord(Object key, Instant updatedAt, Map<String, Object> values) {
}
