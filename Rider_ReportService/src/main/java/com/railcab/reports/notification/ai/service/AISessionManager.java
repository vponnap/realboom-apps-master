package com.railcab.reports.notification.ai.service;

import org.springframework.stereotype.Component;

import java.util.concurrent.ConcurrentHashMap;

@Component
public class AISessionManager {

    private final ConcurrentHashMap<String, Object> sessionMap = new ConcurrentHashMap<>();

    public void addSession(String user, Object client) {
        sessionMap.put(user, client);
    }

    public Object getSession(String user) {
        return sessionMap.get(user);
    }

    public void removeSession(String user) {
        sessionMap.remove(user);
    }

    public void closeConnection(String user) {
        Object conn = sessionMap.get(user);
        if (conn instanceof AutoCloseable closeable) {
            try {
                closeable.close();
            } catch (Exception e) {
                e.printStackTrace();
            }
        }
    }
}
