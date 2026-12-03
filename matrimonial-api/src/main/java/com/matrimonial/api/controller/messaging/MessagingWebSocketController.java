package com.matrimonial.api.controller.messaging;

import com.matrimonial.api.dto.SendMessageRequest;
import com.matrimonial.api.dto.TypingIndicatorRequest;
import com.matrimonial.api.exception.ApiException;
import com.matrimonial.api.service.messaging.MessagingService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.messaging.handler.annotation.MessageExceptionHandler;
import org.springframework.messaging.handler.annotation.MessageMapping;
import org.springframework.messaging.handler.annotation.Payload;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.stereotype.Controller;

import java.security.Principal;
import java.util.LinkedHashMap;
import java.util.Map;

@Slf4j
@Controller
@RequiredArgsConstructor
public class MessagingWebSocketController {

    private final MessagingService messagingService;
    private final SimpMessagingTemplate simpMessagingTemplate;

    @MessageMapping("/messages.send")
    public void sendMessage(@Payload SendMessageRequest request, Principal principal) {
        try {
            messagingService.sendMessage(principal.getName(), request);
        } catch (ApiException e) {
            // Handled here rather than by @MessageExceptionHandler so the
            // failure can carry the request's correlation id - the handler is
            // given the exception, not the payload that caused it.
            sendError(principal, e.getErrorCode(), e.getMessage(), request.getClientMessageId());
        }
    }

    @MessageMapping("/messages.typing")
    public void notifyTyping(@Payload TypingIndicatorRequest request, Principal principal) {
        messagingService.notifyTyping(principal.getName(), request.getConversationId(), request.isTyping());
    }

    /** Still the safety net for every other destination (typing), and for anything
     *  thrown outside the send handler's own try. */
    @MessageExceptionHandler(ApiException.class)
    public void handleApiException(ApiException ex, Principal principal) {
        sendError(principal, ex.getErrorCode(), ex.getMessage(), null);
    }

    private void sendError(Principal principal, String errorCode, String message, String clientMessageId) {
        log.warn("WebSocket send rejected for user {}: {} - {}", principal.getName(), errorCode, message);
        Map<String, String> payload = new LinkedHashMap<>();
        payload.put("errorCode", errorCode);
        payload.put("message", message);
        if (clientMessageId != null) {
            payload.put("clientMessageId", clientMessageId);
        }
        simpMessagingTemplate.convertAndSendToUser(principal.getName(), "/queue/errors", payload);
    }
}
