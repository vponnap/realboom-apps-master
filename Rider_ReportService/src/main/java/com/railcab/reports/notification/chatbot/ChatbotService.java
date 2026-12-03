package com.railcab.reports.notification.chatbot;

import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.stereotype.Service;
import org.springframework.web.client.RestTemplate;
import org.springframework.web.util.UriComponentsBuilder;

import java.net.URI;
import java.util.LinkedHashMap;
import java.util.Map;

@Service
@Slf4j
public class ChatbotService {

    private final RestTemplate restTemplate;

    @Value("${chatbot.base-url:}")
    private String chatbotBaseUrl;

    public ChatbotService(RestTemplate restTemplate) {
        this.restTemplate = restTemplate;
    }

    public String getBotReply(String sessionId, String message) {
        try {
            URI uri = URI.create(chatbotBaseUrl);
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("sessionId", sessionId);
            payload.put("message", message);

            HttpHeaders headers = new HttpHeaders();
            headers.add(HttpHeaders.CONTENT_TYPE, "application/json");

            log.info("Calling chatbot via POST url={} sessionId={}", uri, sessionId);
            ResponseEntity<Map> response = restTemplate.exchange(
                uri,
                HttpMethod.POST,
                new HttpEntity<>(payload, headers),
                Map.class
            );
            String text = extractMessage(response.getBody());
            if (text != null) {
                return text;
            }
        } catch (Exception ex) {
            log.warn("Chatbot POST call failed: {}", ex.getMessage());
        }

        try {
            String url = UriComponentsBuilder.fromHttpUrl(chatbotBaseUrl)
                .queryParam("sessionId", sessionId)
                .queryParam("message", message)
                .toUriString();
            log.info("Calling chatbot via GET url={}", url);
            ResponseEntity<Map> response = restTemplate.getForEntity(url, Map.class);
            String text = extractMessage(response.getBody());
            if (text != null) {
                return text;
            }
        } catch (Exception ex) {
            log.warn("Chatbot GET-with-query call failed: {}", ex.getMessage());
        }

        try {
            URI uri = URI.create(chatbotBaseUrl);
            log.info("Calling chatbot via plain GET url={}", uri);
            ResponseEntity<Map> response = restTemplate.getForEntity(uri, Map.class);
            String text = extractMessage(response.getBody());
            if (text != null) {
                return text;
            }
        } catch (Exception ex) {
            log.warn("Chatbot plain GET call failed: {}", ex.getMessage());
        }

        return "No response from chatbot";
    }

    private String extractMessage(Map body) {
        if (body == null) {
            return null;
        }
        Object message = body.get("message");
        if (message != null) {
            return message.toString();
        }
        Object text = body.get("text");
        if (text != null) {
            return text.toString();
        }
        Object response = body.get("response");
        if (response != null) {
            return response.toString();
        }
        Object reply = body.get("reply");
        if (reply != null) {
            return reply.toString();
        }
        return null;
    }
}
