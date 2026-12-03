package com.rider.rideservice.config;

import com.rider.rideservice.websocket.WebSocketConstants;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;

/**
 * Simple STOMP endpoint at /ws with an in-process broker under /topic — one
 * topic per ride (/topic/rides/{rideId}). See RideEventPublisher for what's
 * broadcast and the README for the reconnect contract.
 */
@Configuration
@EnableWebSocketMessageBroker
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        // Native WebSocket endpoint for mobile clients (stomp_dart_client / stomp.js over ws://).
        registry.addEndpoint(ConfigConstants.WS_ENDPOINT).setAllowedOriginPatterns(ConfigConstants.ALLOWED_ORIGIN_PATTERN);
        // SockJS fallback for browser-based ops/support tooling.
        registry.addEndpoint(ConfigConstants.WS_SOCKJS_ENDPOINT).setAllowedOriginPatterns(ConfigConstants.ALLOWED_ORIGIN_PATTERN).withSockJS();
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker(WebSocketConstants.BROKER_PREFIX);
        config.setApplicationDestinationPrefixes("/app");
    }
}
