package com.railcab.reports.notification.websocket;

import org.springframework.stereotype.Component;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

@Component
public class PresenceManager {

    private final ConcurrentHashMap<String, Set<String>> userSessions = new ConcurrentHashMap<>();

    public void userConnected(String username, String sessionId) {
        userSessions
            .computeIfAbsent(username, k -> ConcurrentHashMap.newKeySet())
            .add(sessionId);
    }

    public void userDisconnected(String username, String sessionId) {
        Set<String> sessions = userSessions.get(username);
        if (sessions != null) {
            sessions.remove(sessionId);
            if (sessions.isEmpty()) {
                userSessions.remove(username);
            }
        }
    }

    public boolean isOnline(String username) {
        return userSessions.containsKey(username);
    }

    public Set<String> getOnlineUsers() {
        return userSessions.keySet();
    }
}
