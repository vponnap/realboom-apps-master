package com.railcab.reports.notification.chatbot;

import lombok.Data;

import java.util.List;

@Data
public class ParsedAIResponse {

    private String text;
    private List<String> suggestions;
}
