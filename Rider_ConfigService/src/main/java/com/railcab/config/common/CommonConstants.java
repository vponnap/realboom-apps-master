package com.railcab.config.common;

/** Fixed values shared by every feature: response texts, error codes and paging limits. */
public final class CommonConstants {

    private CommonConstants() {
    }

    /** Largest page an admin list may request. */
    public static final int MAX_PAGE_SIZE = 100;

    /** Page size used when the client sends none. */
    public static final int DEFAULT_PAGE_SIZE = 20;

    /** Upper bound for a single page or list query, protecting the database from unbounded reads. */
    public static final int MAX_LIST_SIZE = 1000;

    public static final String SUCCESS_MESSAGE = "Success";
    public static final String DELETED_MESSAGE = "Deleted";
    public static final String VALIDATION_FAILED_MESSAGE = "Validation failed";
    public static final String VALIDATION_ERROR_CODE = "VALIDATION_ERROR";
    public static final String MALFORMED_INPUT_MESSAGE = "Malformed or missing request input";
    public static final String METHOD_NOT_ALLOWED_MESSAGE = "Method not allowed";
    public static final String UNSUPPORTED_MEDIA_TYPE_MESSAGE = "Unsupported media type";
    public static final String NOT_FOUND_MESSAGE = "Not found";
    public static final String UNEXPECTED_ERROR_MESSAGE = "An unexpected error occurred. Please try again later.";
}
