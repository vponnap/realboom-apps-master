package com.matrimonial.api.service.messaging;

import org.junit.jupiter.api.Test;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.support.GenericMessage;
import org.springframework.web.socket.messaging.SessionConnectedEvent;
import org.springframework.web.socket.messaging.SessionDisconnectEvent;

import java.security.Principal;

import static org.assertj.core.api.Assertions.assertThat;

class PresenceServiceTest {

    private final PresenceService presenceService = new PresenceService();

    private SessionConnectedEvent connectedEvent(String userId) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create();
        accessor.setUser(principal(userId));
        return new SessionConnectedEvent(this, new GenericMessage<>(new byte[0], accessor.getMessageHeaders()), principal(userId));
    }

    private SessionDisconnectEvent disconnectEvent(String userId) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create();
        accessor.setUser(principal(userId));
        return new SessionDisconnectEvent(this, new GenericMessage<>(new byte[0], accessor.getMessageHeaders()), "session-1",
                org.springframework.web.socket.CloseStatus.NORMAL, principal(userId));
    }

    private Principal principal(String userId) {
        return () -> userId;
    }

    @Test
    void userIsOnlineAfterConnecting() {
        presenceService.onSessionConnected(connectedEvent("user-1"));

        assertThat(presenceService.isOnline("user-1")).isTrue();
    }

    @Test
    void userIsOfflineBeforeConnecting() {
        assertThat(presenceService.isOnline("user-1")).isFalse();
    }

    @Test
    void userGoesOfflineAfterDisconnecting() {
        presenceService.onSessionConnected(connectedEvent("user-1"));
        presenceService.onSessionDisconnect(disconnectEvent("user-1"));

        assertThat(presenceService.isOnline("user-1")).isFalse();
    }

    @Test
    void userStaysOnlineUntilLastConnectionCloses() {
        presenceService.onSessionConnected(connectedEvent("user-1"));
        presenceService.onSessionConnected(connectedEvent("user-1"));

        presenceService.onSessionDisconnect(disconnectEvent("user-1"));
        assertThat(presenceService.isOnline("user-1")).isTrue();

        presenceService.onSessionDisconnect(disconnectEvent("user-1"));
        assertThat(presenceService.isOnline("user-1")).isFalse();
    }

    @Test
    void disconnectWithoutPriorConnectDoesNotThrow() {
        presenceService.onSessionDisconnect(disconnectEvent("user-never-connected"));

        assertThat(presenceService.isOnline("user-never-connected")).isFalse();
    }
}
