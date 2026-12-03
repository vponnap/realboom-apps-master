package com.rider.rideservice.websocket;

import org.springframework.beans.factory.ObjectProvider;
import org.springframework.messaging.Message;
import org.springframework.messaging.simp.SimpMessageHeaderAccessor;
import org.springframework.messaging.simp.broker.AbstractBrokerMessageHandler;
import org.springframework.messaging.simp.broker.SimpleBrokerMessageHandler;
import org.springframework.stereotype.Component;

/**
 * Asks this instance's in-process STOMP broker whether anyone connected here is subscribed to a message's destination,
 * using the broker's own subscription registry (the same lookup the broker does when it sends), so the answer can never
 * drift from what the broker would deliver. When it cannot tell (no simple broker, or a destination outside
 * {@value WebSocketConstants#BROKER_PREFIX}) it answers yes, so nothing is ever skipped by mistake.
 */
@Component
public class LocalStompSubscribers {

    private final ObjectProvider<AbstractBrokerMessageHandler> brokers;
    private volatile SimpleBrokerMessageHandler broker;

    public LocalStompSubscribers(ObjectProvider<AbstractBrokerMessageHandler> brokers) {
        this.brokers = brokers;
    }

    /** False only when the broker is sure no local session is subscribed to the message's destination. */
    public boolean hasSubscribers(Message<?> message) {
        String destination = SimpMessageHeaderAccessor.getDestination(message.getHeaders());
        if (destination == null || !destination.startsWith(WebSocketConstants.BROKER_PREFIX)) {
            return true;
        }
        SimpleBrokerMessageHandler handler = simpleBroker();
        if (handler == null) {
            return true;
        }
        return !handler.getSubscriptionRegistry().findSubscriptions(message).isEmpty();
    }

    private SimpleBrokerMessageHandler simpleBroker() {
        SimpleBrokerMessageHandler found = broker;
        if (found == null) {
            found = brokers.orderedStream()
                    .filter(SimpleBrokerMessageHandler.class::isInstance)
                    .map(SimpleBrokerMessageHandler.class::cast)
                    .findFirst()
                    .orElse(null);
            broker = found;
        }
        return found;
    }
}
