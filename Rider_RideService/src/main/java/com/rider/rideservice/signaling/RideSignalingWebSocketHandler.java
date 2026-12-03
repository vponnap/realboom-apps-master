package com.rider.rideservice.signaling;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.rider.rideservice.chat.service.RideParticipantAccess;
import com.rider.rideservice.repository.RideRequestRepository;
import com.rider.rideservice.security.AuthPrincipal;
import com.rider.rideservice.security.JwtService;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.socket.CloseStatus;
import org.springframework.web.socket.TextMessage;
import org.springframework.web.socket.WebSocketSession;
import org.springframework.web.socket.handler.TextWebSocketHandler;

import java.util.List;

/**
 * Raw WebSocket at {@code /ws-signal/{rideId}?token=<jwt>} relaying WebRTC signaling between a
 * ride's customer and driver. Ported from Rider_BookingsAPI. The gateway lets the upgrade through
 * unauthenticated (browsers cannot set headers on it), so the JWT is validated here, and, new
 * relative to the monolith, only the ride's own customer or assigned driver may join its room.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RideSignalingWebSocketHandler extends TextWebSocketHandler {

    private final RideSignalingService signalingService;
    private final JwtService jwtService;
    private final RideRequestRepository rideRequestRepository;
    private final ObjectMapper objectMapper;

    @Override
    public void afterConnectionEstablished(WebSocketSession session) throws Exception {
        String[] parts = session.getUri().getPath().split("/");
        String rideId = parts[parts.length - 1];

        String userId;
        try {
            String token = parseToken(session.getUri().getQuery());
            userId = jwtService.extractUserId(token);
            String role = jwtService.extractRole(token);
            var ride = rideRequestRepository.findById(rideId)
                    .orElseThrow(() -> new IllegalArgumentException("Ride not found: " + rideId));
            RideParticipantAccess.resolveRole(ride, new AuthPrincipal(userId, role), false);
        } catch (Exception e) {
            log.warn("[Signaling] rejected session {}: {}", session.getId(), e.getMessage());
            session.close(CloseStatus.NOT_ACCEPTABLE);
            return;
        }

        session.getAttributes().put(SignalingConstants.ATTR_RIDE_ID, rideId);
        session.getAttributes().put(SignalingConstants.ATTR_USER_ID, userId);

        List<String> peerIds = signalingService.registerInRoom(rideId, userId, session);

        SignalingMessage joined = SignalingMessage.builder()
                .type(SignalingConstants.TYPE_JOINED)
                .senderId(userId)
                .peerIds(peerIds)
                .build();
        session.sendMessage(new TextMessage(objectMapper.writeValueAsString(joined)));

        if (!peerIds.isEmpty()) {
            SignalingMessage peerJoined = SignalingMessage.builder()
                    .type(SignalingConstants.TYPE_PEER_JOINED)
                    .senderId(userId)
                    .build();
            signalingService.relayMessage(rideId, userId, peerJoined);
        }
    }

    @Override
    protected void handleTextMessage(WebSocketSession session, TextMessage message) throws Exception {
        String rideId = (String) session.getAttributes().get(SignalingConstants.ATTR_RIDE_ID);
        String userId = (String) session.getAttributes().get(SignalingConstants.ATTR_USER_ID);
        if (rideId == null || userId == null) return;

        SignalingMessage msg = objectMapper.readValue(message.getPayload(), SignalingMessage.class);
        signalingService.relayMessage(rideId, userId, msg);
    }

    @Override
    public void afterConnectionClosed(WebSocketSession session, CloseStatus status) {
        String rideId = (String) session.getAttributes().get(SignalingConstants.ATTR_RIDE_ID);
        String userId = (String) session.getAttributes().get(SignalingConstants.ATTR_USER_ID);
        if (rideId == null || userId == null) return;

        signalingService.removeFromRoom(rideId, userId);
        log.info("[Signaling] {} left room {}", userId, rideId);
    }

    private String parseToken(String query) {
        if (query == null) return "";
        for (String part : query.split("&")) {
            if (part.startsWith("token=")) return part.substring("token=".length());
        }
        return "";
    }
}
