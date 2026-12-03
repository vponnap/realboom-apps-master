package com.rider.rideservice.signaling;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.connection.MessageListener;
import org.springframework.stereotype.Component;

import java.nio.charset.StandardCharsets;

/** Runs on every instance and hands relayed signaling messages to its locally connected sockets. */
@Component
@RequiredArgsConstructor
@Slf4j
public class SignalingRelayListener implements MessageListener {

    private final RideSignalingService signalingService;
    private final ObjectMapper objectMapper;

    @Override
    public void onMessage(Message message, byte[] pattern) {
        try {
            SignalingRelayEnvelope envelope = objectMapper.readValue(
                    new String(message.getBody(), StandardCharsets.UTF_8), SignalingRelayEnvelope.class);
            signalingService.deliverLocally(envelope.rideId(), envelope.fromUserId(), envelope.message());
        } catch (Exception e) {
            log.warn("[Signaling] failed to process relayed message: {}", e.getMessage());
        }
    }
}
