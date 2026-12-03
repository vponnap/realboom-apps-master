package com.railcab.train.search;

/**
 * Port for the train-search tunables that can change at run time. The application layer reads them
 * through this interface only; where the values come from (properties, live config) is an adapter concern.
 */
public interface SearchSettings {

    /** Maximum public search requests one client may make per minute. Read on every check. */
    int searchRateLimitPerMinute();
}
