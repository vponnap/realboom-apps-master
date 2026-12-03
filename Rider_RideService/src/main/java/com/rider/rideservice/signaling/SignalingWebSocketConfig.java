package com.rider.rideservice.signaling;

import com.rider.rideservice.config.ConfigConstants;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

/** Registers the raw ride-call signaling endpoint alongside the STOMP {@code /ws} endpoint. */
@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class SignalingWebSocketConfig implements WebSocketConfigurer {

    private final RideSignalingWebSocketHandler handler;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        // Served at the exact client-facing path (/api/v1/ride/...); the gateway forwards it unchanged.
        registry.addHandler(handler, SignalingConstants.HANDLER_PATH).setAllowedOriginPatterns(ConfigConstants.ALLOWED_ORIGIN_PATTERN);
    }
}
