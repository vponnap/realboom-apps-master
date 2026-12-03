package com.railcab.wallet.common;

/** Fixed messages of the response envelope and the exception handler. */
public final class CommonConstants {

    private CommonConstants() {
    }

    public static final String VALIDATION_FAILED = "Validation failed";
    public static final String MALFORMED_INPUT = "Malformed or missing request input";
    public static final String METHOD_NOT_ALLOWED = "Method not allowed";
    public static final String UNSUPPORTED_MEDIA_TYPE = "Unsupported media type";
    public static final String NOT_FOUND = "Not found";
    public static final String CONCURRENT_CHANGE = "The record was changed by another request; reload and try again";
    public static final String CONFLICT = "The request conflicts with the current state of the ledger";
    /** HTTP 413, used for an export over the line cap. */
    public static final int CONTENT_TOO_LARGE_STATUS = 413;
    public static final String UNEXPECTED = "An unexpected error occurred. Please try again later.";
}
