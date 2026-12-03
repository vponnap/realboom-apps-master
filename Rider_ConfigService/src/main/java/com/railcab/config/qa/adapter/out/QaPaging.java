package com.railcab.config.qa.adapter.out;

import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;

/**
 * Page requests for the QA queries. The shared {@code PageRequests} caps a page at 1000 rows; the QA analyses and exports
 * read up to 5000 (or 10000 endpoint rows) in one go, each with its own named cap, so they build their own requests.
 */
public final class QaPaging {

    private QaPaging() {
    }

    /**
     * A sorted request.
     *
     * @param page zero-based page; negatives are treated as 0
     * @param size wanted size, clamped to 1..{@code max}
     * @param sort the ordering
     * @param max  the cap of this query (a named constant of {@code QaConstants})
     */
    public static Pageable of(int page, int size, Sort sort, int max) {
        return PageRequest.of(Math.max(page, 0), limit(size, max), sort);
    }

    /** The size clamped to 1..{@code max}. */
    public static int limit(int size, int max) {
        return Math.min(Math.max(size, 1), max);
    }
}
