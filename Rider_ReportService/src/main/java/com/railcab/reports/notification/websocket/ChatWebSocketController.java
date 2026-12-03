package com.railcab.reports.notification.websocket;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.railcab.reports.constants.EnumHelper;
import com.railcab.reports.security.ReportsPrincipal;
import com.railcab.reports.notification.ai.service.AIService;
import com.railcab.reports.notification.chatbot.ChatRequest;
import com.railcab.reports.notification.chatbot.ChatResponse;
import com.railcab.reports.notification.chatbot.ParsedAIResponse;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.Header;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.simp.annotation.SendToUser;
import org.springframework.security.core.Authentication;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

@Slf4j
@Controller
@RequiredArgsConstructor
public class ChatWebSocketController {

    private final AIService aiService;

    @MessageMapping("/chat.send")
    @SendToUser(value = "/queue/reply", broadcast = false)
    public ChatResponse receiveMessage(
        ChatRequest request,
        Principal principal,
        @Header("simpSessionId") String simpSessionId
    ) {
        log.info("request {}", request);

        String username = principal != null ? principal.getName() : null;
        String sessionId = simpSessionId;

        if (principal instanceof Authentication auth) {
            Object principalObj = auth.getPrincipal();
            if (principalObj instanceof ReportsPrincipal user) {
                username = user.userId();
                sessionId = user.userId();
            } else if (auth.getName() != null && !auth.getName().isBlank()) {
                username = auth.getName();
                sessionId = auth.getName();
            }
        }

        if (username == null || username.isBlank()) {
            username = "guest-" + simpSessionId;
        }
        if (sessionId == null || sessionId.isBlank()) {
            sessionId = username;
        }

        username = username.replaceAll("[^a-zA-Z0-9_-]", "");
        sessionId = sessionId.replaceAll("[^a-zA-Z0-9_-]", "");

        log.info("Session Id: {}", sessionId);
        log.info("Username: {}", username);
        log.info("request: {}", request);

        try {
            String botRawResponse = aiService.getAIResponse(sessionId, request.getMessage(), request.getMetadata()).block();
            log.info("Received bot response: {}", botRawResponse);

            ParsedAIResponse parsed = parseAIResponse(botRawResponse);
            EnumHelper.MessageType responseType =
                parsed.getSuggestions() != null && !parsed.getSuggestions().isEmpty()
                    ? EnumHelper.MessageType.SUGGESTIONS
                    : EnumHelper.MessageType.TEXT;

            ChatResponse.ChatResponseBuilder builder = ChatResponse.builder()
                .text(parsed.getText())
                .sender("AI")
                .timestamp(LocalDateTime.now())
                .type(responseType);

            if (parsed.getSuggestions() != null && !parsed.getSuggestions().isEmpty()) {
                builder.suggestions(parsed.getSuggestions());
            }

            ChatResponse response = builder.build();
            return response;
        } catch (Exception error) {
            log.error("Chatbot flow failed for username={} sessionId={}", username, sessionId, error);
            ChatResponse errorResponse = ChatResponse.builder()
                .text("AI is temporarily unavailable")
                .sender("SYSTEM")
                .timestamp(LocalDateTime.now())
                .type(EnumHelper.MessageType.ERROR)
                .build();

            return errorResponse;
        }
    }

    private ParsedAIResponse parseAIResponse(String aiResponse) {
        ObjectMapper mapper = new ObjectMapper();
        ParsedAIResponse result = new ParsedAIResponse();

        try {
            JsonNode node = mapper.readTree(aiResponse);
            result.setText(extractText(node, aiResponse));

            List<String> suggestions = extractSuggestions(node, "suggestions");
            if (suggestions.isEmpty()) {
                suggestions = extractSuggestions(node, "questions");
            }
            if (suggestions.isEmpty()) {
                suggestions = extractSuggestions(node, "options");
            }
            if (!suggestions.isEmpty()) {
                result.setSuggestions(suggestions);
            }
        } catch (Exception e) {
            result.setText(aiResponse);
        }

        return result;
    }

    private String extractText(JsonNode node, String fallback) {
        if (node.hasNonNull("assistant_response")) {
            return node.get("assistant_response").asText();
        }
        if (node.hasNonNull("text")) {
            return node.get("text").asText();
        }
        if (node.hasNonNull("answer")) {
            return node.get("answer").asText();
        }
        if (node.hasNonNull("message")) {
            return node.get("message").asText();
        }
        if (node.hasNonNull("response")) {
            return node.get("response").asText();
        }
        if (node.hasNonNull("reply")) {
            return node.get("reply").asText();
        }
        return fallback;
    }

    private List<String> extractSuggestions(JsonNode node, String fieldName) {
        List<String> values = new ArrayList<>();
        JsonNode arrayNode = node.get(fieldName);
        if (arrayNode == null || !arrayNode.isArray()) {
            return values;
        }

        arrayNode.forEach(item -> {
            if (item.isTextual()) {
                values.add(item.asText());
                return;
            }
            if (item.hasNonNull("text")) {
                values.add(item.get("text").asText());
                return;
            }
            if (item.hasNonNull("message")) {
                values.add(item.get("message").asText());
                return;
            }
            if (item.hasNonNull("question")) {
                values.add(item.get("question").asText());
            }
        });

        return values;
    }
}
