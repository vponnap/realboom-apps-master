package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

/** A file that cannot be attached - wrong type, too large, or unreadable. */
public class InvalidMessageAttachmentException extends ApiException {
    public InvalidMessageAttachmentException(String message) {
        super(HttpStatus.BAD_REQUEST, "INVALID_MESSAGE_ATTACHMENT", message);
    }
}
