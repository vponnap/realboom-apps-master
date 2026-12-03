package com.matrimonial.api.service.messaging;

import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Tracks online/offline presence from STOMP session lifecycle events. A user is only marked
 * offline once their LAST connection closes, so multi-tab/multi-device sessions don't flicker
 * offline while another tab is still connected.
 */
@Service
public class PresenceService {

    private final ConcurrentHashMap<String, Integer> connectionsByUserId = new ConcurrentHashMap<>();

    @EventListener
    public void onSessionConnected(SessionConnectedEvent event) {
        String userId = resolveUserId(event.getUser());
        if (userId != null) {
            connectionsByUserId.merge(userId, 1, Integer::sum);
        }
    }

    @EventListener
    public void onSessionDisconnect(SessionDisconnectEvent event) {
        String userId = resolveUserId(event.getUser());
        if (userId != null) {
            connectionsByUserId.computeIfPresent(userId, (id, count) -> count <= 1 ? null : count - 1);
        }
    }

    public boolean isOnline(String userId) {
        return connectionsByUserId.containsKey(userId);
    }

    private String resolveUserId(Principal principal) {
        return principal != null ? principal.getName() : null;
    }
}
