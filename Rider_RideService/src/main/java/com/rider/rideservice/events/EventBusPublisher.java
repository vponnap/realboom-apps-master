package com.rider.rideservice.events;

/**
 * Fans a domain event out to an external message bus (Kafka) for downstream consumers —
 * independent of any in-process Spring {@code ApplicationEvent} handling. Mirrors
 * {@code com.rider.bookingsapi.events.EventBusPublisher}'s role exactly; unlike that service,
 * this one has no pluggable-provider switch (no {@code rider.events.provider} config) since
 * Kafka is the only backend this microservice needs — {@link KafkaEventBusPublisher} is
 * registered as the sole implementing bean.
 */
public interface EventBusPublisher {
    void publish(String topic, Object payload);
}
