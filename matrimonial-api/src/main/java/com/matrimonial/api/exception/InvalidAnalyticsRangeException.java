package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class InvalidAnalyticsRangeException extends ApiException {
    public InvalidAnalyticsRangeException(String message, String messageKey) {
        super(HttpStatus.BAD_REQUEST, "INVALID_ANALYTICS_RANGE", message, messageKey, null);
    }

    public InvalidAnalyticsRangeException(String message, String messageKey, Object[] messageArgs) {
        super(HttpStatus.BAD_REQUEST, "INVALID_ANALYTICS_RANGE", message, messageKey, messageArgs);
    }
}
