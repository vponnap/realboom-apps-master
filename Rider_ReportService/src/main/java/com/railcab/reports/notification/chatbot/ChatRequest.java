package com.railcab.reports.notification.chatbot;

import lombok.Data;

import java.util.Map;

@Data
public class ChatRequest {
    private String id;
    private String sender;
    private String message;
    private String timestamp;
    private Map<String, Object> metadata;
}
