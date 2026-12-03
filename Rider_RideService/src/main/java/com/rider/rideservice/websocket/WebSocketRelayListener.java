package com.rider.rideservice.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.messaging.support.MessageBuilder;
import org.springframework.stereotype.Component;
import org.springframework.util.MimeTypeUtils;

import java.nio.charset.StandardCharsets;

/**
 * The only place in this service that actually calls {@code SimpMessagingTemplate}, once
 * {@link WebSocketRelayPublisher} is in the picture — see that class's javadoc for why. Runs on
 * every instance (each instance's {@code RedisMessageListenerContainer} subscribes
 * independently), including the instance that originated the message, so every instance's own
 * locally-connected STOMP clients receive the frame.
 * <p>
 * The payload is forwarded as the exact JSON the publisher wrote (content type {@code application/json}, as the
 * broker's Jackson converter would have set), rather than being parsed into a {@code Map} and serialized again, and
 * nothing is sent when no client on this instance is subscribed to the destination ({@link LocalStompSubscribers}).
 * Messages arrive here one at a time, in Redis order, through an {@link OrderedMessageListener} (see RedisConfig).
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class WebSocketRelayListener implements MessageListener {

    private final SimpMessagingTemplate messagingTemplate;
    private final ObjectMapper objectMapper;
    private final LocalStompSubscribers localSubscribers;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            WebSocketRelayEnvelope envelope = objectMapper.readValue(message.getBody(), WebSocketRelayEnvelope.class);
            if (envelope.destination() == null || envelope.payloadJson() == null) {
                log.warn("Dropping relayed WebSocket message without a destination or payload");
                return;
            }
            SimpMessageHeaderAccessor headers = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
            headers.setDestination(envelope.destination());
            headers.setContentType(MimeTypeUtils.APPLICATION_JSON);
            headers.setLeaveMutable(true);
            org.springframework.messaging.Message<byte[]> frame = MessageBuilder.createMessage(
                    envelope.payloadJson().getBytes(StandardCharsets.UTF_8), headers.getMessageHeaders());
            if (!localSubscribers.hasSubscribers(frame)) {
                return;
            }
            messagingTemplate.send(envelope.destination(), frame);
        } catch (Exception e) {
            log.warn("Failed to relay WebSocket message from Redis pub/sub: {}", e.getMessage());
        }
    }
}
