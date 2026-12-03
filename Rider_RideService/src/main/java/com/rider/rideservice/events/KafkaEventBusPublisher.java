package com.rider.rideservice.events;

import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

/** Enqueues with the caller's transaction. Broker failure never loses a committed event. */
@Component
@RequiredArgsConstructor
public class KafkaEventBusPublisher implements EventBusPublisher {
    private final DurableEventOutbox outbox;
    private final ObjectMapper objectMapper;
    @Override
    @Transactional
    public void publish(String topic, Object payload) {
        ObjectNode json = objectMapper.valueToTree(payload);
        String id = UUID.randomUUID().toString();
        json.put("eventId", id);
        json.put("schemaVersion", 1);
        String key = json.path("rideId").asText(id);
        if (json.has("requestObject"))
            key = json.path("requestObject").path("variables").path("rideId").asText(key);
        outbox.enqueue(id, topic, key, json.toString());
    }
}
