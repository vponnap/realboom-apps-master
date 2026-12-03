package com.railcab.searchsync.domain.job;

/**
 * Where a job writes.
 *
 * @param index    index name (SearchAPI's {@code railcab.search.index-name})
 * @param strategy how the index is handled
 */
public record JobTarget(String index, IndexStrategy strategy) {

    public JobTarget {
        strategy = strategy == null ? IndexStrategy.IN_PLACE : strategy;
    }
}
