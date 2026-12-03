package com.rider.rideservice.client;

import com.rider.rideservice.client.dto.CommonNmsRequest;
import com.rider.rideservice.client.dto.NotificationRequest;
import com.rider.rideservice.events.EventBusPublisher;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import java.util.UUID;

/** Delivery shares the ride transaction, then retries independently through Kafka. */
@Component
public class NmsServiceClient {
    private final EventBusPublisher events;
    private final String topic;
    public NmsServiceClient(EventBusPublisher events,
            @Value("${rider.notifications.topic:railcab-notification-events}") String topic) {
        this.events = events;
        this.topic = topic;
    }
    @Transactional
    public void notify(NotificationRequest request) {
        if (request == null || request.getEvent() == null) return;
        events.publish(topic, new CommonNmsRequest(UUID.randomUUID().toString(), request));
    }
}
