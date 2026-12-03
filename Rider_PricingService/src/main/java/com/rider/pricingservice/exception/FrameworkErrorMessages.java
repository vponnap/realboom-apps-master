package com.rider.pricingservice.exception;

/**
 * Plain-language messages for errors Spring raises itself before or around a controller (no such path, wrong HTTP method, unsupported
 * content type, missing parameter). They are fixed text, so a response never carries a class name or a path from the code.
 */
final class FrameworkErrorMessages {

    static final String NOT_FOUND = "Not found.";
    static final String METHOD_NOT_ALLOWED = "This request method is not supported here.";
    static final String UNSUPPORTED_MEDIA_TYPE = "This content type is not supported.";
    static final String NOT_ACCEPTABLE = "This response format is not available.";
    static final String BAD_REQUEST = "The request could not be understood. Check the parameters.";

    private FrameworkErrorMessages() {
    }
}
