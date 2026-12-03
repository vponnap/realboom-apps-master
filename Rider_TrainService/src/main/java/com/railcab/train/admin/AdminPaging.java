package com.railcab.train.admin;

/** Normalises the one-based {@code page} / {@code pageSize} query parameters admin screens send. */
public final class AdminPaging {

    /** Largest page an admin list may request. */
    public static final int MAX_PAGE_SIZE = 100;

    private AdminPaging() {
    }

    /**
     * @param page one-based page from the client, may be null
     * @return a page number of at least 1
     */
    public static int page(Integer page) {
        return Math.max(1, page == null ? 1 : page);
    }

    /**
     * @param pageSize requested size, may be null
     * @param fallback size used when none was requested
     * @return a size between 1 and {@link #MAX_PAGE_SIZE}
     */
    public static int size(Integer pageSize, int fallback) {
        return Math.min(MAX_PAGE_SIZE, Math.max(1, pageSize == null ? fallback : pageSize));
    }

    /**
     * @param search raw search text, may be null
     * @return the trimmed text, or null when blank
     */
    public static String search(String search) {
        return search != null && !search.isBlank() ? search.trim() : null;
    }
}
