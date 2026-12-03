package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class ConversationAccessDeniedException extends ApiException {
    public ConversationAccessDeniedException() {
        super(HttpStatus.FORBIDDEN, "CONVERSATION_ACCESS_DENIED", "You are not a participant in this conversation");
    }
}
