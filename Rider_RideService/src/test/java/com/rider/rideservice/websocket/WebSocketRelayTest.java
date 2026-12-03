package com.rider.rideservice.websocket;

import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.messaging.MessageHeaders;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessagingTemplate;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.util.MimeTypeUtils;

import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class WebSocketRelayTest {

    private final ObjectMapper mapper = new ObjectMapper();
    private StringRedisTemplate redis;
    private WebSocketRelayPublisher publisher;

    @BeforeEach
    void setUp() {
        redis = mock(StringRedisTemplate.class);
        publisher = new WebSocketRelayPublisher(redis, mapper);
    }

    @Test
    void relayOutsideTransactionPublishesImmediatelyToRelayChannel() throws Exception {
        publisher.relay("/topic/rides/r1", Map.of("a", 1));

        ArgumentCaptor<String> body = ArgumentCaptor.forClass(String.class);
        verify(redis).convertAndSend(eq(WebSocketConstants.RELAY_CHANNEL), body.capture());
        WebSocketRelayEnvelope env = mapper.readValue(body.getValue(), WebSocketRelayEnvelope.class);
        assertThat(env.destination()).isEqualTo("/topic/rides/r1");
        assertThat(mapper.readTree(env.payloadJson()).get("a").asInt()).isEqualTo(1);
    }

    @Test
    void relayInsideTransactionWaitsForCommit() {
        TransactionSynchronizationManager.initSynchronization();
        TransactionSynchronizationManager.setActualTransactionActive(true);
        try {
            publisher.relay("/topic/x", Map.of("k", "v"));
            verify(redis, never()).convertAndSend(anyString(), anyString());
            for (TransactionSynchronization s : TransactionSynchronizationManager.getSynchronizations()) {
                s.afterCommit();
            }
            verify(redis).convertAndSend(eq(WebSocketConstants.RELAY_CHANNEL), anyString());
        } finally {
            TransactionSynchronizationManager.setActualTransactionActive(false);
            TransactionSynchronizationManager.clearSynchronization();
        }
    }

    @Test
    void redisFailureIsSwallowed() {
        doThrow(new IllegalStateException("redis down")).when(redis).convertAndSend(anyString(), anyString());
        publisher.relay("/topic/x", Map.of("k", "v"));
        verify(redis).convertAndSend(anyString(), anyString());
    }

    @Test
    void unserialisablePayloadIsSwallowed() {
        publisher.relay("/topic/x", new Object());
        verify(redis, never()).convertAndSend(anyString(), anyString());
    }

    @Test
    void rideEventPublisherBroadcastsOnRideTopic() {
        WebSocketRelayPublisher relay = mock(WebSocketRelayPublisher.class);
        RideEventPublisher events = new RideEventPublisher(relay);

        events.publish("r1", "RIDE_COMPLETED", "PAYMENT_PENDING", "msg", com.rider.rideservice.shared.Money.of(new BigDecimal("10"), "INR"));
        events.publish("r1", "NO_DRIVER", "NO_DRIVER");

        ArgumentCaptor<Object> payload = ArgumentCaptor.forClass(Object.class);
        verify(relay, org.mockito.Mockito.times(2)).relay(eq("/topic/rides/r1"), payload.capture());
        RideEventMessage first = (RideEventMessage) payload.getAllValues().get(0);
        assertThat(first.getEvent()).isEqualTo("RIDE_COMPLETED");
        assertThat(first.getFinalFare().value()).isEqualByComparingTo("10");
        RideEventMessage second = (RideEventMessage) payload.getAllValues().get(1);
        assertThat(second.getMessage()).isNull();
        assertThat(second.getFinalFare()).isNull();
    }

    private static Message redisMessage(String body) {
        Message msg = mock(Message.class);
        when(msg.getBody()).thenReturn(body.getBytes(StandardCharsets.UTF_8));
        return msg;
    }

    @Test
    @SuppressWarnings("unchecked")
    void listenerForwardsTheRawPayloadJsonAsAnApplicationJsonFrame() throws Exception {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        LocalStompSubscribers subscribers = mock(LocalStompSubscribers.class);
        when(subscribers.hasSubscribers(any())).thenReturn(true);
        WebSocketRelayListener listener = new WebSocketRelayListener(template, mapper, subscribers);
        String payload = "{\"event\":\"X\",\"fare\":150.50,\"note\":null}";
        String json = mapper.writeValueAsString(new WebSocketRelayEnvelope("/topic/rides/r1", payload));

        listener.onMessage(redisMessage(json), null);

        ArgumentCaptor<org.springframework.messaging.Message<byte[]>> frame = ArgumentCaptor.forClass(org.springframework.messaging.Message.class);
        verify(template).send(eq("/topic/rides/r1"), frame.capture());
        // Byte for byte what the publisher wrote: no Map round trip (150.50 stays 150.50, nulls stay).
        assertThat(new String(frame.getValue().getPayload(), StandardCharsets.UTF_8)).isEqualTo(payload);
        assertThat(frame.getValue().getHeaders().get(MessageHeaders.CONTENT_TYPE)).isEqualTo(MimeTypeUtils.APPLICATION_JSON);
        assertThat(SimpMessageHeaderAccessor.getDestination(frame.getValue().getHeaders())).isEqualTo("/topic/rides/r1");
        verify(template, never()).convertAndSend(anyString(), any(Object.class));
    }

    @Test
    void listenerSkipsDestinationsWithNoLocalSubscriber() throws Exception {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        LocalStompSubscribers subscribers = mock(LocalStompSubscribers.class);
        when(subscribers.hasSubscribers(any())).thenReturn(false);
        WebSocketRelayListener listener = new WebSocketRelayListener(template, mapper, subscribers);
        String json = mapper.writeValueAsString(new WebSocketRelayEnvelope("/topic/rides/r1", "{}"));

        listener.onMessage(redisMessage(json), null);

        verify(template, never()).send(anyString(), any());
    }

    @Test
    void listenerDropsMalformedOrIncompleteMessagesWithoutThrowing() throws Exception {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        LocalStompSubscribers subscribers = mock(LocalStompSubscribers.class);
        when(subscribers.hasSubscribers(any())).thenReturn(true);
        WebSocketRelayListener listener = new WebSocketRelayListener(template, mapper, subscribers);

        listener.onMessage(redisMessage("not json"), null);
        listener.onMessage(redisMessage(mapper.writeValueAsString(new WebSocketRelayEnvelope(null, "{}"))), null);
        listener.onMessage(redisMessage(mapper.writeValueAsString(new WebSocketRelayEnvelope("/topic/x", null))), null);

        verify(template, never()).send(anyString(), any());
    }

    @Test
    void listenerSwallowsBrokerFailures() throws Exception {
        SimpMessagingTemplate template = mock(SimpMessagingTemplate.class);
        LocalStompSubscribers subscribers = mock(LocalStompSubscribers.class);
        when(subscribers.hasSubscribers(any())).thenReturn(true);
        doThrow(new IllegalStateException("broker down")).when(template).send(anyString(), any());
        WebSocketRelayListener listener = new WebSocketRelayListener(template, mapper, subscribers);

        listener.onMessage(redisMessage(mapper.writeValueAsString(new WebSocketRelayEnvelope("/topic/x", "{}"))), null);

        verify(template).send(eq("/topic/x"), any());
    }
}
