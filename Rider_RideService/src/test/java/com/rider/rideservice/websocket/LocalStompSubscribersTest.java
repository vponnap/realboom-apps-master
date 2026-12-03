package com.rider.rideservice.websocket;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.SimpMessageType;
import org.springframework.messaging.simp.broker.AbstractBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.messaging.support.ExecutorSubscribableChannel;
import org.springframework.messaging.support.MessageBuilder;

import java.util.List;
import java.util.stream.Stream;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/** The subscriber check uses the real simple-broker registry, so it agrees with what the broker would deliver. */
class LocalStompSubscribersTest {

    private SimpleBrokerMessageHandler broker;
    private LocalStompSubscribers subscribers;

    @BeforeEach
    @SuppressWarnings("unchecked")
    void setUp() {
        broker = new SimpleBrokerMessageHandler(new ExecutorSubscribableChannel(), new ExecutorSubscribableChannel(),
                new ExecutorSubscribableChannel(), List.of(WebSocketConstants.BROKER_PREFIX));
        ObjectProvider<AbstractBrokerMessageHandler> provider = mock(ObjectProvider.class);
        when(provider.orderedStream()).thenAnswer(inv -> Stream.of(broker));
        subscribers = new LocalStompSubscribers(provider);
    }

    private void subscribe(String session, String destination) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.SUBSCRIBE);
        accessor.setSessionId(session);
        accessor.setSubscriptionId("sub-" + session);
        accessor.setDestination(destination);
        broker.getSubscriptionRegistry().registerSubscription(
                MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders()));
    }

    private static Message<byte[]> to(String destination) {
        SimpMessageHeaderAccessor accessor = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);
        accessor.setDestination(destination);
        return MessageBuilder.createMessage(new byte[0], accessor.getMessageHeaders());
    }

    @Test
    void subscribedDestinationHasSubscribersOthersDoNot() {
        subscribe("s1", "/topic/rides/r1");

        assertThat(subscribers.hasSubscribers(to("/topic/rides/r1"))).isTrue();
        assertThat(subscribers.hasSubscribers(to("/topic/rides/r2"))).isFalse();
        assertThat(subscribers.hasSubscribers(to("/topic/rides/r1/location"))).isFalse();
    }

    @Test
    void destinationsTheBrokerDoesNotServeAreNeverSkipped() {
        SimpMessageHeaderAccessor noDestination = SimpMessageHeaderAccessor.create(SimpMessageType.MESSAGE);

        assertThat(subscribers.hasSubscribers(to("/user/u1/queue/x"))).isTrue();
        assertThat(subscribers.hasSubscribers(
                MessageBuilder.createMessage(new byte[0], noDestination.getMessageHeaders()))).isTrue();
    }

    @Test
    @SuppressWarnings("unchecked")
    void withoutASimpleBrokerEverythingIsDelivered() {
        ObjectProvider<AbstractBrokerMessageHandler> none = mock(ObjectProvider.class);
        when(none.orderedStream()).thenAnswer(inv -> Stream.empty());

        assertThat(new LocalStompSubscribers(none).hasSubscribers(to("/topic/rides/r1"))).isTrue();
    }
}
