package com.rider.rideservice.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/**
 * Fixes the WebSocket broker's single-instance ceiling: {@code WebSocketConfig} registers an
 * in-memory {@code enableSimpleBroker}, which only fans a STOMP frame out to clients connected
 * to <em>this JVM</em>. Run more than one instance behind a load balancer and a driver
 * connected to instance A never sees an event a request handled by instance B publishes.
 * <p>
 * Every current STOMP publisher in this service (RideEventPublisher, ChatService,
 * CallSignalingService, DriverLocationRelayService) is expected to route through
 * {@link #relay} instead of calling {@code SimpMessagingTemplate} directly. This publishes the
 * destination + serialized payload on the {@code ride-ws-relay} Redis pub/sub channel; every
 * instance (including the one that published) is also subscribed via
 * {@link WebSocketRelayListener}, which is the only place that actually calls
 * {@code SimpMessagingTemplate.convertAndSend} — so all instances' locally-connected clients
 * receive the frame, not just the instance that handled the originating HTTP request.
 * <p>
 * Chosen over standing up a dedicated STOMP-capable broker (RabbitMQ+STOMP plugin, ActiveMQ)
 * because this service already depends on Redis for {@code RideLockService} — no new
 * infrastructure is required. Redis pub/sub does not persist/replay messages to a temporarily
 * disconnected subscriber, but that gap already existed before this fix and is covered the same
 * way it always was: REST ({@code GET /rides/{rideId}}) stays authoritative, and a reconnecting
 * client simply re-fetches current state (see RideEventPublisher's original javadoc).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WebSocketRelayPublisher {

    private final StringRedisTemplate stringRedisTemplate;
    private final ObjectMapper objectMapper;

    public void relay(String destination, Object payload) {
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override public void afterCommit() { publishNow(destination, payload); }
                    });
            return;
        }
        publishNow(destination, payload);
    }

    private void publishNow(String destination, Object payload) {
        try {
            String payloadJson = objectMapper.writeValueAsString(payload);
            String envelope = objectMapper.writeValueAsString(new WebSocketRelayEnvelope(destination, payloadJson));
            stringRedisTemplate.convertAndSend(WebSocketConstants.RELAY_CHANNEL, envelope);
        } catch (Exception e) {
            // A Redis hiccup must never fail the ride/chat/call/location operation that
            // triggered this broadcast — same non-fatal philosophy as every outbound client.
            log.warn("Failed to relay WebSocket message to destination '{}': {}", destination, e.getMessage());
        }
    }
}
