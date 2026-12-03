package com.railcab.config.common;

/** Normalises the one-based {@code page} / {@code pageSize} query parameters the admin screens send. */
public final class AdminPaging {

    private AdminPaging() {
    }

    /** One-based page from the client (null or below 1 gives 1). */
    public static int page(Integer page) {
        return Math.max(1, page == null ? 1 : page);
    }

    /** Zero-based page index for the repository ports. */
    public static int index(Integer page) {
        return page(page) - 1;
    }

    /**
     * Page size between 1 and {@link CommonConstants#MAX_PAGE_SIZE}; {@link CommonConstants#DEFAULT_PAGE_SIZE} when
     * none was requested.
     */
    public static int size(Integer pageSize) {
        return Math.min(CommonConstants.MAX_PAGE_SIZE,
                Math.max(1, pageSize == null ? CommonConstants.DEFAULT_PAGE_SIZE : pageSize));
    }

    /** Trimmed text, or null when blank. */
    public static String text(String value) {
        return value != null && !value.isBlank() ? value.trim() : null;
    }
}
