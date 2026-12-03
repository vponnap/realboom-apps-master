package com.railcab.reports.notification.ai.service;
import com.railcab.reports.notification.websocket.PresenceEvent;
import com.railcab.reports.notification.websocket.PresenceManager;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

@Slf4j
@Component
public class WebSocketDisconnectListener {

    private final AISessionManager sessionManager;
    private final SimpMessagingTemplate messagingTemplate;
    private final PresenceManager presenceManager;

    public WebSocketDisconnectListener(AISessionManager sessionManager,SimpMessagingTemplate messagingTemplate,
                                       PresenceManager presenceManager) {
        this.sessionManager = sessionManager;
        this.messagingTemplate = messagingTemplate;
        this.presenceManager = presenceManager;
    }

    @EventListener
    public void handleDisconnect(SessionDisconnectEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String username = accessor.getUser() != null
            ? accessor.getUser().getName()
            : null;
        String sessionId = accessor.getSessionId();
        log.info("User disconnected → username={}, sessionId={}", username, sessionId);
        if (username != null) {
            // cleanup AI session
            sessionManager.removeSession(username);
            // Optional: close AI connection if persistent
            sessionManager.closeConnection(username);
            log.info("Cleaned up AI session for user: {}", username);
            presenceManager.userDisconnected(username, sessionId);
            log.info("User OFFLINE → {}", username);
            messagingTemplate.convertAndSend("/topic/presence",
                new PresenceEvent(username, "OFFLINE"));
        }
    }

    @EventListener
    public void handleConnect(SessionConnectedEvent event) {
        StompHeaderAccessor accessor = StompHeaderAccessor.wrap(event.getMessage());
        String username = accessor.getUser() != null
            ? accessor.getUser().getName()
            : "anonymous";
        String sessionId = accessor.getSessionId();
        log.info("User connected → username={}, sessionId={}", username, sessionId);
        // store session mapping
        sessionManager.addSession(username, sessionId);
        // Optional: initialize AI session
        log.info("Initialized AI session for user: {}", username);
        // 🔥 Broadcast presence
        presenceManager.userConnected(username, sessionId);
        log.info("User ONLINE → {}", username);
        messagingTemplate.convertAndSend("/topic/presence",
            new PresenceEvent(username, "ONLINE"));
    }
}
