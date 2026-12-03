package com.rider.rideservice.events;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/**
 * Fans every {@link RideLifecycleEvent} out to Kafka (topic {@code ride-lifecycle}), ported
 * from Rider_BookingsAPI's {@code RideLifecycleEventBridge}. Listening via {@code @EventListener}
 * rather than injecting {@link EventBusPublisher} directly into
 * {@link com.rider.rideservice.service.RideLifecycleLogger} keeps that class free of any
 * knowledge of Kafka — any future in-process observer (metrics, a second event-bus provider)
 * can subscribe to the same {@link RideLifecycleEvent} without RideLifecycleLogger changing at all.
 */
@Component
@RequiredArgsConstructor
@Slf4j
public class RideLifecycleEventBridge {

    private final EventBusPublisher eventBusPublisher;

    @EventListener
    public void onLifecycleEvent(RideLifecycleEvent event) {
        eventBusPublisher.publish(RideEventConstants.TOPIC_RIDE_LIFECYCLE, event);
    }
}
