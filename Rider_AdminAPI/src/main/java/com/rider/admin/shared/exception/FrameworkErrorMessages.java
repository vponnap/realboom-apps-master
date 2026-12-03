package com.rider.admin.shared.exception;

/**
 * Plain-language messages for errors Spring raises itself before or around a controller (no such path, wrong HTTP method, a parameter
 * of the wrong type), and for an outage of a sibling service. They are fixed text, so a response never carries a class name or a
 * path from the code.
 */
final class FrameworkErrorMessages {

    static final String NOT_FOUND = "Not found.";
    static final String METHOD_NOT_ALLOWED = "This request method is not supported here.";
    static final String UNSUPPORTED_MEDIA_TYPE = "This content type is not supported.";
    static final String NOT_ACCEPTABLE = "This response format is not available.";
    static final String BAD_REQUEST = "The request could not be understood. Check the parameters.";
    static final String SERVICE_UNAVAILABLE = "A service this page depends on is temporarily unavailable; please try again shortly.";

    private FrameworkErrorMessages() {
    }
}
