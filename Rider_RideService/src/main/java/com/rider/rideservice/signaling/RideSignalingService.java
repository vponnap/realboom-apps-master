package com.rider.rideservice.signaling;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;

import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Signaling for the raw {@code /ws-signal/{rideId}} WebSocket, ported from Rider_BookingsAPI and
 * kept stateless: the only per-instance data is the registry of this instance's own open
 * sockets (a connection cannot live anywhere else). Room membership lives in Redis, and every
 * message is published on {@link SignalingConstants#RELAY_CHANNEL} so
 * {@link SignalingRelayListener} on each instance delivers it to whichever peer is connected
 * there. Two parties of a ride may therefore sit on different instances with no sticky routing.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class RideSignalingService {

    private final Map<String, ConcurrentHashMap<String, WebSocketSession>> localSessions =
            new ConcurrentHashMap<>();
    private final StringRedisTemplate redis;
    private final ObjectMapper objectMapper;

    /** Adds the user to the ride's room and returns the ids of peers already in it. */
    public List<String> registerInRoom(String rideId, String userId, WebSocketSession session) {
        localSessions.computeIfAbsent(rideId, k -> new ConcurrentHashMap<>()).put(userId, session);
        String key = SignalingConstants.ROOM_KEY_PREFIX + rideId;
        Set<String> members = redis.opsForSet().members(key);
        List<String> peers = new ArrayList<>(members == null ? Set.of() : members);
        peers.remove(userId);
        redis.opsForSet().add(key, userId);
        redis.expire(key, SignalingConstants.ROOM_TTL);
        log.info("[Signaling] {} joined room {}, peers={}", userId, rideId, peers);
        return peers;
    }

    /** Removes the user from the room and tells the remaining peers, on whichever instance. */
    public void removeFromRoom(String rideId, String userId) {
        ConcurrentHashMap<String, WebSocketSession> local = localSessions.get(rideId);
        if (local != null) {
            local.remove(userId);
            if (local.isEmpty()) localSessions.remove(rideId);
        }
        redis.opsForSet().remove(SignalingConstants.ROOM_KEY_PREFIX + rideId, userId);
        relayMessage(rideId, userId, SignalingMessage.builder()
                .type(SignalingConstants.TYPE_PEER_DISCONNECTED)
                .senderId(userId)
                .build());
    }

    /** Publishes a message for delivery to its target peer, or to everyone else in the room. */
    public void relayMessage(String rideId, String fromUserId, SignalingMessage message) {
        message.setSenderId(fromUserId);
        try {
            redis.convertAndSend(SignalingConstants.RELAY_CHANNEL,
                    objectMapper.writeValueAsString(new SignalingRelayEnvelope(rideId, fromUserId, message)));
        } catch (Exception e) {
            log.warn("[Signaling] relay error in room {}: {}", rideId, e.getMessage());
        }
    }

    /** Delivers a relayed message to this instance's own sockets only. */
    void deliverLocally(String rideId, String fromUserId, SignalingMessage message) {
        ConcurrentHashMap<String, WebSocketSession> room = localSessions.get(rideId);
        if (room == null) return;
        try {
            String json = objectMapper.writeValueAsString(message);
            if (message.getTargetId() != null && !message.getTargetId().isBlank()) {
                WebSocketSession target = room.get(message.getTargetId());
                if (target != null && target.isOpen()) sendSafe(target, json);
            } else {
                room.forEach((uid, session) -> {
                    if (!uid.equals(fromUserId) && session.isOpen()) sendSafe(session, json);
                });
            }
        } catch (Exception e) {
            log.warn("[Signaling] delivery error in room {}: {}", rideId, e.getMessage());
        }
    }

    private void sendSafe(WebSocketSession session, String json) {
        try {
            synchronized (session) {
                session.sendMessage(new TextMessage(json));
            }
        } catch (IOException e) {
            log.warn("[Signaling] send error to {}: {}", session.getId(), e.getMessage());
        }
    }
}
