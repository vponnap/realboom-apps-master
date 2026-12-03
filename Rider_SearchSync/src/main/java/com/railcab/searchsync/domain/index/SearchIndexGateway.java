package com.railcab.searchsync.domain.index;

import com.railcab.searchsync.domain.error.FatalIndexException;
import com.railcab.searchsync.domain.error.TransientIndexException;
import java.util.Collection;
import java.util.List;
import java.util.Map;

/**
 * Port to the search index (Elasticsearch). Request-level problems are reported as {@link TransientIndexException}
 * (worth retrying) or {@link FatalIndexException} (not); per-item results of a bulk come back in {@link BulkOutcome}.
 */
public interface SearchIndexGateway {

    /** Whether an index or alias of this name exists. */
    boolean exists(String name);

    /** The concrete indices behind a name (the index itself, or those an alias points to). */
    List<String> concreteIndices(String name);

    /**
     * Creates the index with the mapping Rider_SearchAPI uses. {@code shards}/{@code replicas} below 0 mean "leave to
     * Elasticsearch", which is what SearchAPI does.
     */
    void create(String index, int shards, int replicas);

    /** Sends one bulk request. */
    BulkOutcome bulk(String index, List<BulkAction> actions);

    /** Makes written documents searchable. */
    void refresh(String index);

    /** Number of documents of a model, optionally restricted to an owner key. */
    long count(String index, String model, String ownerKey);

    /**
     * Next page of documents of a model (optionally of one owner key) after the given model key, ordered by model key.
     */
    List<ScannedDocument> scan(String index, String model, String ownerKey, String afterModelKey, int size);

    /** The stored sources of the given ids (missing ids are absent from the result). */
    Map<String, Map<String, Object>> sources(String index, Collection<String> ids);
}
