package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class MessageAccessDeniedException extends ApiException {
    public MessageAccessDeniedException() {
        super(HttpStatus.FORBIDDEN, "MESSAGE_ACCESS_DENIED", "Only the sender can delete this message");
    }
}
