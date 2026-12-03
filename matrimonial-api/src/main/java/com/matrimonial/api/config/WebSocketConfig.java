package com.matrimonial.api.config;

import org.springframework.http.HttpHeaders;
import com.matrimonial.api.util.SecurityConstants;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.matrimonial.api.service.identity.UamTokenVerifier;
import lombok.RequiredArgsConstructor;
import org.springframework.context.annotation.Configuration;
import org.springframework.messaging.Message;
import org.springframework.messaging.MessageChannel;
import org.springframework.messaging.converter.DefaultContentTypeResolver;
import org.springframework.messaging.converter.MappingJackson2MessageConverter;
import org.springframework.messaging.converter.MessageConverter;
import org.springframework.messaging.simp.config.ChannelRegistration;
import org.springframework.messaging.simp.config.MessageBrokerRegistry;
import org.springframework.messaging.simp.stomp.StompCommand;
import org.springframework.messaging.simp.stomp.StompHeaderAccessor;
import org.springframework.messaging.support.ChannelInterceptor;
import org.springframework.messaging.support.MessageHeaderAccessor;
import org.springframework.web.socket.config.annotation.EnableWebSocketMessageBroker;
import org.springframework.web.socket.config.annotation.StompEndpointRegistry;
import org.springframework.web.socket.config.annotation.WebSocketMessageBrokerConfigurer;
import org.springframework.util.MimeTypeUtils;

import java.util.List;

/**
 * STOMP-over-WebSocket for live message delivery. Unlike a client-self-reported user id
 * (spoofable), the CONNECT frame's Authorization header is validated against the same JWT
 * used for the REST API, so SimpMessagingTemplate.convertAndSendToUser(...) always resolves
 * to a genuinely authenticated user. Single in-process broker is enough for MVP1 - a
 * multi-instance deployment would need a broker relay (e.g. RabbitMQ STOMP relay) instead of
 * enableSimpleBroker, since each instance would otherwise only see its own connected sessions.
 */
@Configuration
@EnableWebSocketMessageBroker
@RequiredArgsConstructor
public class WebSocketConfig implements WebSocketMessageBrokerConfigurer {

    private final UamTokenVerifier tokenVerifier;
    private final ObjectMapper objectMapper;

    /**
     * Without this the STOMP broker builds its own ObjectMapper
     * (Jackson2ObjectMapperBuilder.json()), which never sees Spring Boot's Jackson
     * auto-configuration - so WRITE_DATES_AS_TIMESTAMPS stays enabled and every Instant
     * goes out over the socket as a JSON number, while the exact same DTO returned from a
     * REST controller goes out as an ISO-8601 string. Clients that parse MessageResponse
     * with one parser (the shape is identical either way, by design) then break on
     * whichever channel they did not test. Reusing Boot's ObjectMapper keeps the two
     * channels byte-for-byte consistent.
     */
    @Override
    public boolean configureMessageConverters(List<MessageConverter> messageConverters) {
        DefaultContentTypeResolver resolver = new DefaultContentTypeResolver();
        // STOMP clients routinely omit content-type on SEND; everything on this socket is
        // JSON, so treat a missing one as such rather than failing conversion silently.
        resolver.setDefaultMimeType(MimeTypeUtils.APPLICATION_JSON);

        MappingJackson2MessageConverter converter = new MappingJackson2MessageConverter();
        converter.setObjectMapper(objectMapper);
        converter.setContentTypeResolver(resolver);
        messageConverters.add(converter);

        // false = do not also register the defaults, whose Jackson converter is the
        // mis-configured one this override exists to replace.
        return false;
    }

    @Override
    public void registerStompEndpoints(StompEndpointRegistry registry) {
        registry.addEndpoint(ApiPaths.WS).setAllowedOriginPatterns("*").withSockJS();
        registry.addEndpoint(ApiPaths.WS_RAW).setAllowedOriginPatterns("*");
    }

    @Override
    public void configureMessageBroker(MessageBrokerRegistry config) {
        config.enableSimpleBroker("/topic", "/queue");
        config.setApplicationDestinationPrefixes("/app");
    }

    @Override
    public void configureClientInboundChannel(ChannelRegistration registration) {
        registration.interceptors(new ChannelInterceptor() {
            @Override
            public Message<?> preSend(Message<?> message, MessageChannel channel) {
                StompHeaderAccessor accessor = MessageHeaderAccessor.getAccessor(message, StompHeaderAccessor.class);
                if (accessor != null && StompCommand.CONNECT.equals(accessor.getCommand())) {
                    String authHeader = accessor.getFirstNativeHeader(HttpHeaders.AUTHORIZATION);
                    String userId = extractUserId(authHeader);
                    accessor.setUser(new StompPrincipal(userId));
                }
                return message;
            }

            private String extractUserId(String authHeader) {
                if (authHeader == null || !authHeader.startsWith(SecurityConstants.BEARER_PREFIX)) {
                    throw new org.springframework.messaging.MessagingException("Missing or malformed Authorization header on CONNECT");
                }
                String token = authHeader.substring(SecurityConstants.BEARER_PREFIX.length());
                return tokenVerifier.verifyAndGetUserId(token)
                        .orElseThrow(() -> new org.springframework.messaging.MessagingException("Invalid or expired token"));
            }
        });
    }
}
