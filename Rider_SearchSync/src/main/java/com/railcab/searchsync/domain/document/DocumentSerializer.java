package com.railcab.searchsync.domain.document;

import java.util.Collection;

/** Port: turns a {@link SearchDocument} into the JSON Elasticsearch stores, exactly as Rider_SearchAPI would store it. */
public interface DocumentSerializer {

    /** The full document source (what an index action sends). */
    String toIndexJson(SearchDocument document);

    /**
     * The partial source for a merge: the document's fields, plus an explicit JSON {@code null} for each of
     * {@code mappedSlots} (and the owner key) the document does not have, so a cleared value is cleared in the index.
     */
    String toMergeJson(SearchDocument document, Collection<String> mappedSlots);
}
