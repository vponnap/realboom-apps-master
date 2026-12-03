package com.railcab.config.persistence;

import com.railcab.config.common.CommonConstants;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Builds Spring Data {@link Pageable}s from the plain {@code page} / {@code size} integers used by
 * the repository ports, so no port leaks a Spring Data type. Out-of-range input is clamped rather
 * than rejected: a negative page becomes 0 and the size is held between 1 and {@link CommonConstants#MAX_LIST_SIZE}.
 */
public final class PageRequests {

    private PageRequests() {
    }

    /**
     * Creates an unsorted page request (the query itself carries its ordering).
     *
     * @param page zero-based page index; negatives are treated as 0
     * @param size page size; clamped to 1..{@value CommonConstants#MAX_LIST_SIZE}
     * @return the page request
     */
    public static Pageable of(int page, int size) {
        return PageRequest.of(Math.max(page, 0), clampSize(size));
    }

    /**
     * Creates a sorted page request.
     *
     * @param page zero-based page index; negatives are treated as 0
     * @param size page size; clamped to 1..{@value CommonConstants#MAX_LIST_SIZE}
     * @param sort the sort to apply
     * @return the page request
     */
    public static Pageable of(int page, int size, Sort sort) {
        return PageRequest.of(Math.max(page, 0), clampSize(size), sort);
    }

    /**
     * Creates a request for the first {@code limit} rows (page 0), for "top N" style lookups.
     *
     * @param limit the maximum number of rows; clamped to 1..{@value CommonConstants#MAX_LIST_SIZE}
     * @return the page request
     */
    public static Pageable limit(int limit) {
        return PageRequest.of(0, clampSize(limit));
    }

    private static int clampSize(int size) {
        return Math.min(Math.max(size, 1), CommonConstants.MAX_LIST_SIZE);
    }
}
