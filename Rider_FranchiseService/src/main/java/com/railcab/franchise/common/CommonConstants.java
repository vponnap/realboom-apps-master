package com.railcab.franchise.common;

/** Fixed texts and codes of the shared {@link CommonResponseObject} envelope and the error handler. */
public final class CommonConstants {

    private CommonConstants() {
    }

    public static final String SUCCESS_MESSAGE = "Success";
    public static final String VALIDATION_FAILED_MESSAGE = "Validation failed";
    public static final String VALIDATION_ERROR_CODE = "VALIDATION_ERROR";
    /** A sale the wallet refused for good (the payer cannot pay): the caller fails the sale instead of retrying. */
    public static final String SALE_REFUSED_ERROR_CODE = "SALE_REFUSED";
    public static final String MALFORMED_INPUT_MESSAGE = "Malformed or missing request input";
    public static final String METHOD_NOT_ALLOWED_MESSAGE = "Method not allowed";
    public static final String UNSUPPORTED_MEDIA_TYPE_MESSAGE = "Unsupported media type";
    public static final String NOT_FOUND_MESSAGE = "Not found";
    public static final String UNEXPECTED_ERROR_MESSAGE = "An unexpected error occurred. Please try again later.";
    public static final String DOWNSTREAM_UNAVAILABLE_MESSAGE = "A required service is temporarily unavailable; try again shortly";
    public static final String DOWNSTREAM_UNAVAILABLE_CODE = "DOWNSTREAM_UNAVAILABLE";
}
