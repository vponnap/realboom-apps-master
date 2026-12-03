package com.matrimonial.api.dto;

import lombok.Builder;
import lombok.Data;

import java.util.List;

@Data
@Builder
public class ExportedConversationResponse {
    private ConversationResponse conversation;
    private List<MessageResponse> messages;
}
