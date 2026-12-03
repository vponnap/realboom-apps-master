package com.matrimonial.api.exception;

import org.springframework.http.HttpStatus;

public class ConversationNotFoundException extends ApiException {
    public ConversationNotFoundException() {
        super(HttpStatus.NOT_FOUND, "CONVERSATION_NOT_FOUND", "Conversation not found");
    }
}
