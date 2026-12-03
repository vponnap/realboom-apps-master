package com.matrimonial.api.service.search;

/**
 * Fixed values of the Rider_SearchAPI integration (querying, indexing and re-indexing). The slot each profile field is
 * stored in lives in {@link ProfileSearchFields}; per-environment values in {@code SearchProperties}.
 */
public final class SearchConstants {

    public static final String SEARCH_PATH = "/api/v1/search";
    /** Resilient-caller name of the search client. */
    public static final String SEARCH_CALLER = "search";

    // Index stream operations.
    public static final String OPERATION_INDEX = "INDEX";
    public static final String OPERATION_DELETE = "DELETE";

    /** Profiles read per page while re-indexing, in creation order. */
    public static final int REINDEX_PAGE_SIZE = 200;
    public static final String REINDEX_SORT_FIELD = "createdAt";

    private SearchConstants() {
    }
}
