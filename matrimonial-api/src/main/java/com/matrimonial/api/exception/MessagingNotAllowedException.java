package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class MessagingNotAllowedException extends ApiException {
    public MessagingNotAllowedException() {
        super(HttpStatus.FORBIDDEN, "MESSAGING_NOT_ALLOWED", "You can only message a profile once your interest has been mutually accepted");
    }
}
