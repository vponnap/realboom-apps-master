package com.railcab.reports.notification.chatbot;


import com.railcab.reports.constants.EnumHelper;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.List;

@Data
@AllArgsConstructor
@Builder
public class ChatResponse {
    private String text;
    private String sender;
    private LocalDateTime timestamp;
    private EnumHelper.MessageType type;
    private List<String> suggestions;
}
